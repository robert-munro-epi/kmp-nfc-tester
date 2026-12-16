package com.epi.nfctester.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.epi.nfctester.emv.Commands
import com.epi.nfctester.transport.LinkLost
import com.epi.nfctester.transport.NfcTransport
import com.epi.nfctester.transport.TransportException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.yield
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource

/**
 * Range test (06-ui-ux.md section 2.11): sends SELECT PPSE in a loop and shows how well the link holds while
 * the tester moves the phone. The RF field strength itself cannot be read, so the meter is built from the
 * answered rate and the response time.
 */
class RangeTest(private val scope: CoroutineScope, private val timeSource: TimeSource = TimeSource.Monotonic) {
    enum class Level(val label: String) { STRONG("Strong"), OK("OK"), WEAK("Weak"), NONE("No link") }

    data class Stats(
        val linkUp: Boolean = false,
        val sent: Int = 0,
        val answered: Int = 0,
        val drops: Int = 0,
        val lastMs: Long? = null,
        val averageMs: Long? = null,
        /** Answered share of the last [WINDOW] commands, 0 to 1. */
        val recentRate: Double = 0.0,
        val uptimeMs: Long = 0,
        val longestUptimeMs: Long = 0,
        /** From the drop to the phone being found again. */
        val lastReconnectMs: Long? = null,
        val lastSw: String? = null,
    ) {
        /** 0 to 1. */
        val score: Double
            get() {
                if (!linkUp) return 0.0
                val latency = lastMs ?: return recentRate
                val factor = when {
                    latency <= GOOD_MS -> 1.0
                    latency >= SLOW_MS -> 0.4
                    else -> 1.0 - 0.6 * (latency - GOOD_MS) / (SLOW_MS - GOOD_MS)
                }
                return recentRate * factor
            }

        val level: Level
            get() = when {
                !linkUp -> Level.NONE
                score >= 0.85 -> Level.STRONG
                score >= 0.5 -> Level.OK
                else -> Level.WEAK
            }
    }

    var stats by mutableStateOf(Stats())
        private set
    var message by mutableStateOf<String?>(null)
        private set

    /** Pause between commands. */
    var intervalMs by mutableStateOf(100L)

    private var job: Job? = null

    /** Snapshot state, so screens see the end of the loop (a Job's isActive is not observable). */
    var running by mutableStateOf(false)
        private set

    private val recent = ArrayDeque<Boolean>()
    private var totalMs = 0L

    fun start(transport: NfcTransport) {
        if (running) return
        reset()
        running = true
        job = scope.launch {
            try {
                loop(transport)
            } catch (e: TransportException) {
                message = "Stopped: ${e.message ?: e}"
            } finally {
                stats = stats.copy(linkUp = false)
                running = false
            }
        }
    }

    fun stop() {
        job?.cancel()
        message = null
    }

    /** Clears the numbers; the loop keeps going. A setting change drops the link, so it resets too. */
    fun reset() {
        recent.clear()
        totalMs = 0
        stats = Stats(linkUp = stats.linkUp && running)
        message = null
    }

    private suspend fun loop(t: NfcTransport) {
        var droppedAt: TimeMark? = null
        while (true) {
            message = if (droppedAt == null) "Place the phone on the reader" else "Link lost, waiting for the phone"
            val session = t.awaitCard(WAIT) { true } ?: continue
            val up = timeSource.markNow()
            stats = stats.copy(
                linkUp = true,
                lastReconnectMs = droppedAt?.elapsedNow()?.inWholeMilliseconds ?: stats.lastReconnectMs,
            )
            message = null
            try {
                while (true) {
                    stats = stats.copy(sent = stats.sent + 1)
                    val r = try {
                        session.transmit(Commands.selectPpse())
                    } catch (e: LinkLost) {
                        record(false, null)
                        throw e
                    }
                    record(true, r.duration.inWholeMilliseconds, r.sw.toString(16).uppercase().padStart(4, '0'))
                    val uptime = up.elapsedNow().inWholeMilliseconds
                    stats = stats.copy(uptimeMs = uptime, longestUptimeMs = maxOf(stats.longestUptimeMs, uptime))
                    if (intervalMs > 0) delay(intervalMs) else yield()
                }
            } catch (_: LinkLost) {
                droppedAt = timeSource.markNow()
                stats = stats.copy(linkUp = false, drops = stats.drops + 1, uptimeMs = 0)
            }
        }
    }

    private fun record(ok: Boolean, ms: Long?, sw: String? = null) {
        recent.addLast(ok)
        while (recent.size > WINDOW) recent.removeFirst()
        val answered = stats.answered + if (ok) 1 else 0
        if (ms != null) totalMs += ms
        stats = stats.copy(
            answered = answered,
            lastMs = ms ?: stats.lastMs,
            averageMs = if (answered > 0) totalMs / answered else null,
            recentRate = recent.count { it }.toDouble() / recent.size,
            lastSw = sw ?: stats.lastSw,
        )
    }

    companion object {
        const val WINDOW = 20
        const val GOOD_MS = 50L
        const val SLOW_MS = 300L
        val INTERVALS = listOf(0L, 100L, 250L, 500L)
        private val WAIT = 60.seconds
    }
}
