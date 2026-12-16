package com.epi.nfctester.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.epi.nfctester.emv.Commands
import com.epi.nfctester.emv.toHex
import com.epi.nfctester.transport.CardSession
import com.epi.nfctester.transport.Capability
import com.epi.nfctester.transport.LinkLost
import com.epi.nfctester.transport.NfcTransport
import com.epi.nfctester.transport.RemovalResult
import com.epi.nfctester.transport.TransportException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Hardware check with the phone under test (03-transport.md sections 3.6 and 4.3 to 4.4): detection, link
 * stability, silence, lift detection without commands and a second tap. Works with any transport.
 */
class HardwareCheck(private val scope: CoroutineScope, private val timeSource: TimeSource = TimeSource.Monotonic) {
    enum class Status { RUNNING, OK, WARN, FAIL, INFO }

    data class Line(val title: String, val status: Status, val detail: String)

    val lines = mutableStateListOf<Line>()

    /** What the tester should do now. */
    var prompt by mutableStateOf<String?>(null)
        private set
    var remaining by mutableStateOf<Duration?>(null)
        private set
    private var job: Job? = null
    private var skipRequested = false

    /** Snapshot state, so screens see the end of the check (a Job's isActive is not observable). */
    var running by mutableStateOf(false)
        private set

    fun start(transport: NfcTransport) {
        if (running) return
        lines.clear()
        skipRequested = false
        running = true
        job = scope.launch {
            try {
                run(transport)
            } catch (e: TransportException) {
                lines += Line("Stopped", Status.FAIL, e.message ?: e.toString())
            } finally {
                prompt = null
                remaining = null
                running = false
            }
        }
    }

    fun cancel() {
        job?.cancel()
        lines += Line("Stopped", Status.INFO, "Stopped by the tester")
    }

    /** Ends the current wait. */
    fun skip() {
        skipRequested = true
    }

    private val tick: (Duration) -> Boolean = { r ->
        remaining = r
        if (skipRequested) {
            skipRequested = false
            false
        } else {
            true
        }
    }

    private suspend fun run(t: NfcTransport) {
        prompt = "Place the phone under test on the reader and keep it still. On an Android terminal: back to back, the antennas are usually near the cameras."
        var mark = timeSource.markNow()
        var session = t.awaitCard(PLACE_WAIT, tick) ?: run {
            lines += Line("Phone detected", Status.FAIL, "No phone within ${PLACE_WAIT.inWholeSeconds} s")
            return
        }
        lines += Line("Phone detected", Status.OK, "After ${mark.s()}, ATR ${session.atr?.toHex() ?: "none"}")

        prompt = "Keep the phone still: sending $COMMANDS SELECT PPSE."
        remaining = null
        val times = mutableListOf<Long>()
        val sws = linkedSetOf<String>()
        var dropped: Int? = null
        for (i in 0 until COMMANDS) {
            try {
                val r = session.transmit(Commands.selectPpse())
                times += r.duration.inWholeMilliseconds
                sws += r.sw.toString(16).uppercase().padStart(4, '0')
            } catch (_: LinkLost) {
                dropped = i
                break
            }
        }
        val timing = if (times.isEmpty()) "" else ", ${times.min()} to ${times.max()} ms, average ${times.average().toLong()} ms"
        if (dropped == null) {
            lines += Line("Link stability", Status.OK, "$COMMANDS of $COMMANDS answered, SW ${sws.joinToString("/")}$timing")
        } else {
            lines += Line("Link stability", Status.FAIL, "The link dropped after $dropped of $COMMANDS$timing. Try another position.")
            session = again(t, "Link stability") ?: return
        }

        prompt = "Keep the phone still for ${SILENCE.inWholeSeconds} s, nothing is sent."
        delay(SILENCE)
        val present = t.isCardPresent()
        val survived = try {
            session.transmit(Commands.selectPpse())
            true
        } catch (_: LinkLost) {
            false
        }
        lines += Line(
            "${SILENCE.inWholeSeconds} s of silence",
            Status.INFO,
            (if (survived) "The session stayed open" else "The session ended (the phone closed it)") +
                ", presence check said ${present.word()}",
        )
        if (!survived) session = again(t, "Silence") ?: return

        if (Capability.PRESENCE_WITHOUT_APDU !in t.capabilities || t.isCardPresent() == null) {
            lines += Line("Lift without commands", Status.WARN, "This reader cannot see the lift without sending commands. Scenarios ask the tester instead.")
        } else {
            prompt = "Lift the phone now, then keep it away."
            mark = timeSource.markNow()
            when (t.awaitRemoval(LIFT_WAIT, tick)) {
                RemovalResult.GONE -> lines += Line("Lift without commands", Status.OK, "Seen ${mark.s()} after the prompt")
                RemovalResult.STAYED -> lines += Line("Lift without commands", Status.FAIL, "Not seen within ${LIFT_WAIT.inWholeSeconds} s")
                RemovalResult.SKIPPED -> lines += Line("Lift without commands", Status.WARN, "Skipped")
                RemovalResult.UNKNOWN -> lines += Line("Lift without commands", Status.WARN, "The reader could not tell")
            }
            remaining = null
        }

        prompt = "Place the phone on the reader again."
        mark = timeSource.markNow()
        val second = t.awaitCard(PLACE_WAIT, tick)
        if (second == null) {
            lines += Line("Second tap", Status.FAIL, "No phone within ${PLACE_WAIT.inWholeSeconds} s")
            return
        }
        val sw = try {
            second.transmit(Commands.selectPpse()).sw.toString(16).uppercase().padStart(4, '0')
        } catch (_: LinkLost) {
            null
        }
        lines += Line(
            "Second tap",
            if (sw != null) Status.OK else Status.FAIL,
            "Found after ${mark.s()}, " + (sw?.let { "SELECT PPSE SW $it" } ?: "the link dropped on the first command"),
        )
        lines += Line("Done", Status.INFO, "You can lift the phone")
    }

    /** After a lost link: wait for the phone to be found again. */
    private suspend fun again(t: NfcTransport, step: String): CardSession? {
        prompt = "The link dropped. Keep the phone on the reader, or lift and place it again."
        val mark = timeSource.markNow()
        val s = t.awaitCard(PLACE_WAIT, tick)
        lines += if (s != null) {
            Line("Found again", Status.INFO, "After ${mark.s()} ($step)")
        } else {
            Line("Found again", Status.FAIL, "No phone within ${PLACE_WAIT.inWholeSeconds} s, check stopped")
        }
        return s
    }

    /** Markdown for a bug report or the spec. */
    fun report(platform: PlatformInfo, transport: NfcTransport?): String = buildString {
        val info = transport?.info?.value
        appendLine("## Hardware check")
        appendLine()
        appendLine("- Platform: ${platform.name}")
        info?.let { appendLine("- Reader: ${listOfNotNull(it.model, it.name, it.firmware).joinToString(", ")}") }
        appendLine()
        appendLine("| Check | Result | Detail |")
        appendLine("| --- | --- | --- |")
        lines.forEach { appendLine("| ${it.title} | ${it.status} | ${it.detail} |") }
    }

    private fun TimeMark.s(): String = elapsedNow().s()

    private companion object {
        const val COMMANDS = 10
        val PLACE_WAIT = 60.seconds
        val SILENCE = 5.seconds
        val LIFT_WAIT = 30.seconds

        fun Duration.s(): String = "${inWholeMilliseconds / 100 / 10.0} s"
        fun Boolean?.word() = when (this) {
            true -> "present"
            false -> "gone"
            null -> "unknown"
        }
    }
}
