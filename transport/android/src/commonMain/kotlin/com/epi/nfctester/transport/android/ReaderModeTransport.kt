package com.epi.nfctester.transport.android

import com.epi.nfctester.transport.ReaderTuning
import com.epi.nfctester.transport.TunableReader
import com.epi.nfctester.transport.ApduResponse
import com.epi.nfctester.transport.CardSession
import com.epi.nfctester.transport.Capability
import com.epi.nfctester.transport.DeviceInfo
import com.epi.nfctester.transport.FieldControlRefused
import com.epi.nfctester.transport.LinkLost
import com.epi.nfctester.transport.NfcTransport
import com.epi.nfctester.transport.ReaderMissing
import com.epi.nfctester.transport.RemovalResult
import com.epi.nfctester.transport.SelfTestResult
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/** One ISO-DEP connection to the phone (IsoDep on Android). Calls block. */
interface IsoLink {
    /** Historical bytes (NFC-A) or higher layer response (NFC-B). */
    val atr: ByteArray?
    val maxTransceiveLength: Int

    /** ISO-DEP presence check by the NFC controller: no APDU, the wallet app never sees it. */
    val isConnected: Boolean

    /** Data plus SW. Throws [LinkLost] when the phone left. */
    fun transceive(apdu: ByteArray): ByteArray

    fun close()
}

/** The platform side of reader mode: the activity turns polling on and off. */
interface ReaderModeHost {
    /** Null when the phone has no NFC at all. */
    val nfcEnabled: Boolean?
    val model: String

    /** Starts polling. Every connected phone goes to [onLink], on any thread. */
    fun enable(onLink: (IsoLink) -> Unit)

    /** Stops polling, so the field is off (READER_IDLE). */
    fun disable()

    /** Applies at once: reader mode restarts if it is on, which drops a connected phone. */
    fun configure(presenceCheckDelayMs: Int, nfcAOnly: Boolean) {}
}

/**
 * Android phone as the terminal (03-transport.md section 4). Reader mode is on while a tap is expected or a
 * phone is connected, and off otherwise. Android cannot switch the field, so there is no [Capability.FIELD_CONTROL].
 */
class ReaderModeTransport(
    private val host: ReaderModeHost,
    /** Lift detection with presence checks. Set false if hardware shows it is not reliable (03 section 4.4). */
    presenceWithoutApdu: Boolean = true,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO.limitedParallelism(1),
    private val timeSource: TimeSource = TimeSource.Monotonic,
    private val poll: Duration = 100.milliseconds,
) : NfcTransport, TunableReader {
    private var presenceCheckDelayMs = DEFAULT_PRESENCE_CHECK_MS
    private var nfcAOnly = false

    override val tunings: List<ReaderTuning> = listOf(
        ReaderTuning(
            "presence_check", "Presence check every",
            listOf("125" to "125 ms", "250" to "250 ms (default)", "500" to "500 ms", "1000" to "1 s", "2000" to "2 s"),
            current = { presenceCheckDelayMs.toString() },
            set = { presenceCheckDelayMs = it.toInt(); host.configure(presenceCheckDelayMs, nfcAOnly) },
        ),
        ReaderTuning(
            "poll_tech", "Poll for",
            listOf("ab" to "NFC-A and B (default)", "a" to "NFC-A only"),
            current = { if (nfcAOnly) "a" else "ab" },
            set = { nfcAOnly = it == "a"; host.configure(presenceCheckDelayMs, nfcAOnly) },
        ),
    )

    private val _info = MutableStateFlow(DeviceInfo())
    override val info: StateFlow<DeviceInfo> = _info.asStateFlow()

    override val capabilities: Set<Capability> = buildSet {
        add(Capability.TRANSMIT)
        add(Capability.READER_IDLE)
        if (presenceWithoutApdu) add(Capability.PRESENCE_WITHOUT_APDU)
    }

    private val links = Channel<IsoLink>(Channel.UNLIMITED)
    private var current: IsoLink? = null
    private var polling = false

    /** Checks NFC is on. Throws [ReaderMissing] with a tester facing message. */
    suspend fun open(): DeviceInfo = withContext(dispatcher) {
        checkNfc()
        // Reader mode stays on until close: when it is off, Android's own tag scan talks to the phone under
        // test (NDEF check) outside the trace, which can change the wallet's state (seen as CDCVM lost).
        startPolling()
        _info.value
    }

    private fun checkNfc() {
        val enabled = host.nfcEnabled
        _info.value = DeviceInfo(model = "Android reader mode", name = host.model, connected = enabled == true, nfcEnabled = enabled)
        when (enabled) {
            null -> throw ReaderMissing("This phone has no NFC.")
            false -> throw ReaderMissing("NFC is off. Turn it on in Settings, Connected devices, then pick the reader again.")
            true -> Unit
        }
    }

    private fun startPolling() {
        if (polling) return
        polling = true
        host.enable { links.trySend(it) }
    }

    private fun stopPolling() {
        if (!polling) return
        polling = false
        host.disable()
    }

    private fun drop() {
        current?.let { runCatching { it.close() } }
        current = null
    }

    /** The newest connected link, or null. Older and lost links are closed. */
    private fun nextLink(): IsoLink? {
        var found: IsoLink? = null
        while (true) {
            val l = links.tryReceive().getOrNull() ?: break
            found?.let { runCatching { it.close() } }
            found = l
        }
        return found?.takeIf { it.isConnected } ?: found?.let { runCatching { it.close() }; null }
    }

    override suspend fun selfTest(): SelfTestResult {
        val session = awaitCard(SELF_TEST_WAIT) ?: return SelfTestResult(false, "No phone found. Place the phone under test on the back of this phone, then run the self test again.")
        val times = mutableListOf<Long>()
        val sws = mutableSetOf<String>()
        repeat(SELF_TEST_COMMANDS) { i ->
            val r = try {
                session.transmit(SELECT_PPSE)
            } catch (e: LinkLost) {
                return SelfTestResult(false, "The link dropped after $i of $SELF_TEST_COMMANDS SELECT PPSE. Move the phone to find a better spot for the antennas.")
            }
            times += r.duration.inWholeMilliseconds
            sws += r.sw.toString(16).uppercase().padStart(4, '0')
        }
        return SelfTestResult(true, "$SELF_TEST_COMMANDS SELECT PPSE in a row, SW ${sws.joinToString("/")}, ${times.min()} to ${times.max()} ms, average ${times.average().toLong()} ms.")
    }

    override suspend fun awaitCard(timeout: Duration, onTick: (Duration) -> Boolean): CardSession? = withContext(dispatcher) {
        checkNfc()
        current?.let { if (it.isConnected) return@withContext Session(it) else drop() }
        startPolling()
        val start = timeSource.markNow()
        var lastTick: Long? = null
        while (true) {
            nextLink()?.let {
                current = it
                return@withContext Session(it)
            }
            val remaining = timeout - start.elapsedNow()
            if (remaining < Duration.ZERO) return@withContext null
            val whole = remaining.inWholeSeconds
            if (whole != lastTick) {
                if (!onTick(remaining)) return@withContext null
                lastTick = whole
            }
            delay(poll)
        }
        @Suppress("UNREACHABLE_CODE")
        null
    }

    override suspend fun isCardPresent(): Boolean? = withContext(dispatcher) {
        if (Capability.PRESENCE_WITHOUT_APDU !in capabilities) return@withContext null
        current?.isConnected ?: false
    }

    override suspend fun awaitRemoval(timeout: Duration, onTick: (Duration) -> Boolean): RemovalResult = withContext(dispatcher) {
        if (Capability.PRESENCE_WITHOUT_APDU !in capabilities) return@withContext RemovalResult.UNKNOWN
        val link = current ?: return@withContext RemovalResult.GONE
        val start = timeSource.markNow()
        var lastTick: Long? = null
        while (true) {
            if (!link.isConnected) {
                drop()
                return@withContext RemovalResult.GONE
            }
            val remaining = timeout - start.elapsedNow()
            if (remaining < Duration.ZERO) return@withContext RemovalResult.STAYED
            val whole = remaining.inWholeSeconds
            if (whole != lastTick) {
                if (!onTick(remaining)) return@withContext RemovalResult.SKIPPED
                lastTick = whole
            }
            delay(poll)
        }
        @Suppress("UNREACHABLE_CODE")
        RemovalResult.UNKNOWN
    }

    override suspend fun setField(on: Boolean, session: CardSession?) {
        throw FieldControlRefused("Android cannot switch the RF field")
    }

    override fun close() {
        stopPolling()
        drop()
        while (true) links.tryReceive().getOrNull()?.let { runCatching { it.close() } } ?: break
        _info.value = _info.value.copy(connected = false)
    }

    private inner class Session(private val link: IsoLink) : CardSession {
        override val atr: ByteArray? = link.atr

        override suspend fun transmit(apdu: ByteArray): ApduResponse = withContext(dispatcher) {
            if (current !== link) throw LinkLost("The phone left")
            if (apdu.size > link.maxTransceiveLength) {
                throw LinkLost("The command is ${apdu.size} bytes, this phone's NFC controller sends at most ${link.maxTransceiveLength}")
            }
            val start = timeSource.markNow()
            val raw = try {
                link.transceive(apdu)
            } catch (e: LinkLost) {
                drop()
                throw e
            }
            if (raw.size < 2) {
                drop()
                throw LinkLost("Response shorter than a status word")
            }
            ApduResponse.fromBytes(raw, start.elapsedNow())
        }

        /** Android cannot reconnect to the same tag: the session lives while the link does. */
        override suspend fun reconnect(): CardSession? = withContext(dispatcher) {
            if (current === link && link.isConnected) this@Session else null
        }
    }

    companion object {
        val SELECT_PPSE = byteArrayOf(
            0x00, 0xA4.toByte(), 0x04, 0x00, 0x0E,
            0x32, 0x50, 0x41, 0x59, 0x2E, 0x53, 0x59, 0x53, 0x2E, 0x44, 0x44, 0x46, 0x30, 0x31, 0x00,
        )
        const val DEFAULT_PRESENCE_CHECK_MS = 250
        private const val SELF_TEST_COMMANDS = 10
        private val SELF_TEST_WAIT = 15.seconds
    }
}
