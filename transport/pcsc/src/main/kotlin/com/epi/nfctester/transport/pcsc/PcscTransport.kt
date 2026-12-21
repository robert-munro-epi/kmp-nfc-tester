package com.epi.nfctester.transport.pcsc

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
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.util.concurrent.ExecutionException
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource

/**
 * macOS PC/SC transport (03-transport.md section 3). The transport logic runs on one thread ([dispatcher]); each
 * PC/SC call runs on one call thread with a [callTimeout], because PC/SC handles must not be shared across threads and
 * a call can block for ever when the macOS smart card service (ctkpcscd) crashes. A call that times out abandons its
 * thread, resets the PC/SC context and throws [ReaderMissing], so the run ends instead of hanging.
 */
class PcscTransport(
    private val api: PcscApi = SmartcardIoApi(),
    /** Reader chosen by the tester. Null: first supported reader. */
    preferredReader: String? = null,
    private val dispatcher: CoroutineDispatcher = Executors.newSingleThreadExecutor { Thread(it, "pcsc").apply { isDaemon = true } }.asCoroutineDispatcher(),
    private val timeSource: TimeSource = TimeSource.Monotonic,
    private val poll: Duration = 200.milliseconds,
    private val callTimeout: Duration = 10.seconds,
) : NfcTransport {
    private var calls: ExecutorService = callThread()
    private val _info = MutableStateFlow(DeviceInfo())
    override val info: StateFlow<DeviceInfo> = _info.asStateFlow()

    var preferredReader: String? = preferredReader
        set(value) {
            field = value
            reader = null
        }

    private var reader: String? = null
    var profile: ReaderProfile? = null
        private set
    private var fieldMethod: FieldMethod? = null
    private var firmwareRead = false

    /** Card handle used last, for field commands when the runner has no session (field back on after field off). */
    private var lastCard: PcscCard? = null

    override val capabilities: Set<Capability> get() = profile?.capabilities ?: ReaderProfile.GENERIC.capabilities

    /** Reader names for the device panel. */
    suspend fun readers(): List<String> = withContext(dispatcher) { names() }

    /** Finds the reader. Throws [ReaderMissing] with a tester facing message (03 section 3.1). */
    suspend fun open(): DeviceInfo = withContext(dispatcher) {
        ensureReader()
        _info.value
    }

    private fun callThread() = Executors.newSingleThreadExecutor { Thread(it, "pcsc-call").apply { isDaemon = true } }

    /** Runs one PC/SC call on the call thread; see the class comment. */
    private fun <T> call(block: () -> T): T {
        val future = calls.submit<T>(block)
        try {
            return future.get(callTimeout.inWholeMilliseconds, TimeUnit.MILLISECONDS)
        } catch (e: ExecutionException) {
            throw e.cause ?: e
        } catch (_: TimeoutException) {
            calls.shutdownNow()
            calls = callThread()
            reader = null
            lastCard = null
            _info.value = _info.value.copy(connected = false)
            calls.execute { runCatching { api.reset() } }
            throw ReaderMissing(
                "The reader stopped responding for ${callTimeout.inWholeSeconds} s (the macOS smart card service may have crashed). " +
                    "Unplug the reader, plug it back in, then reconnect.",
            )
        }
    }

    private fun names(): List<String> = try {
        call { api.readerNames() }
    } catch (e: PcscUnavailable) {
        throw ReaderMissing("The smart card service is not available (${e.message}).")
    }

    private fun ensureReader(): String {
        reader?.let { return it }
        val names = names()
        val chosen = preferredReader?.let { p -> names.firstOrNull { it == p }?.let { n -> ReaderProfile.forName(n)?.let { n to it } } }
            ?: ReaderProfile.choose(names)
        if (chosen == null) {
            _info.value = DeviceInfo(connected = false)
            throw ReaderMissing(
                if (names.isEmpty()) {
                    "No NFC reader found. Plug in a supported reader (ACR122U, ACR1552U or uTrust 3700 F). ACS readers need the ACS macOS driver from acs.com.hk."
                } else {
                    "No reader that can talk to a phone. Readers present: ${names.joinToString(", ")}."
                },
            )
        }
        val (name, p) = chosen
        if (name != reader) {
            fieldMethod = null
            firmwareRead = false
        }
        reader = name
        profile = p
        _info.value = DeviceInfo(model = p.model, name = name, connected = true, fieldMethod = fieldMethod?.label)
        return name
    }

    private fun checkStillListed(name: String) {
        if (name !in names()) {
            reader = null
            lastCard = null
            _info.value = _info.value.copy(connected = false)
            throw ReaderMissing("The reader was unplugged or stopped responding. Plug it back in, then try again.")
        }
    }

    override suspend fun selfTest(): SelfTestResult = withContext(dispatcher) {
        val name = ensureReader()
        val card = call { api.connect(name) } ?: return@withContext SelfTestResult(false, "Place any NFC card on the reader, then run the self test again.")
        lastCard = card
        readFirmware(card)
        val atr = card.atr.hex()
        if (Capability.FIELD_CONTROL !in capabilities) return@withContext SelfTestResult(true, "Card ATR $atr. This reader has no RF field control in this app.")
        try {
            field(card, false)
            delay(500.milliseconds)
            field(card, true)
            SelfTestResult(true, "Card ATR $atr. RF field off and on with ${fieldMethod?.label}.")
        } catch (e: FieldControlRefused) {
            SelfTestResult(false, "Card ATR $atr. The reader refused the RF field command: ${e.message}")
        } catch (e: LinkLost) {
            SelfTestResult(false, "Card ATR $atr. The card left during the field test, try again.")
        }
    }

    override suspend fun awaitCard(timeout: Duration, onTick: (Duration) -> Boolean): CardSession? = withContext(dispatcher) {
        val name = ensureReader()
        val start = timeSource.markNow()
        var lastTick: Long? = null
        var lastListed = timeSource.markNow()
        while (true) {
            call { api.connect(name) }?.let { card ->
                if (lastCard !== card) lastCard?.let { old -> call { old.disconnect() } }
                lastCard = card
                readFirmware(card)
                return@withContext Session(name, card)
            }
            val remaining = timeout - start.elapsedNow()
            if (remaining < Duration.ZERO) return@withContext null
            if (lastListed.elapsedNow() >= 2.seconds) {
                checkStillListed(name)
                lastListed = timeSource.markNow()
            }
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
        reader?.let { call { api.isCardPresent(it) } }
    }

    override suspend fun awaitRemoval(timeout: Duration, onTick: (Duration) -> Boolean): RemovalResult = withContext(dispatcher) {
        val name = reader ?: return@withContext RemovalResult.UNKNOWN
        val start = timeSource.markNow()
        var lastTick: Long? = null
        while (true) {
            when (call { api.isCardPresent(name) }) {
                null -> return@withContext RemovalResult.UNKNOWN
                false -> return@withContext RemovalResult.GONE
                true -> Unit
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

    override suspend fun setField(on: Boolean, session: CardSession?) = withContext(dispatcher) {
        val card = (session as? Session)?.card ?: lastCard ?: throw LinkLost("No card connection to send the field command through")
        field(card, on)
    }

    /** Field pseudo APDUs go through a connected card, because macOS rejects direct connections (03 section 3.2 rule 1). */
    private fun field(card: PcscCard, on: Boolean) {
        val methods = profile?.fieldMethods.orEmpty()
        if (methods.isEmpty()) throw FieldControlRefused("${profile?.model ?: "This reader"} has no RF field control in this app")
        fieldMethod?.let { known ->
            // A method that already worked: a lost link must reach the caller.
            run(known, card, on)
            return
        }
        val problems = mutableListOf<String>()
        for (method in methods) {
            try {
                run(method, card, on)
            } catch (e: FieldControlRefused) {
                problems += "${method.label}: ${e.message}"
                continue
            } catch (e: LinkLost) {
                if (methods.size == 1) throw e
                problems += "${method.label}: ${e.message}"
                continue
            }
            fieldMethod = method
            _info.value = _info.value.copy(fieldMethod = method.label)
            return
        }
        throw FieldControlRefused(problems.joinToString("; "))
    }

    private fun run(method: FieldMethod, card: PcscCard, on: Boolean) {
        when (method) {
            FieldMethod.PN532 -> {
                val r = send(card, if (on) PN532_FIELD_ON else PN532_FIELD_OFF)
                if (r.sw() != 0x9000) throw FieldControlRefused("the reader returned SW ${r.sw().hex4()}")
            }
            FieldMethod.PART3 -> {
                val r = send(card, if (on) PART3_FIELD_ON else PART3_FIELD_OFF)
                val data = r.copyOf(r.size - 2)
                // Reply C0 03 <index of the rejected command, 00 if none> 90 00, then SW 90 00.
                if (r.sw() != 0x9000 || (data.size >= 3 && data[0] == 0xC0.toByte() && data[2] != 0.toByte())) {
                    throw FieldControlRefused("the Part 3 session command returned ${data.hex()} SW ${r.sw().hex4()}")
                }
            }
            FieldMethod.ESCAPE -> {
                val data = control(card, if (on) ESCAPE_FIELD_ON else ESCAPE_FIELD_OFF)
                if (data.size < 6 || data[0] != 0xE1.toByte()) throw FieldControlRefused("the escape command returned ${data.hex().ifEmpty { "nothing" }}")
            }
        }
    }

    private fun readFirmware(card: PcscCard) {
        if (firmwareRead) return
        firmwareRead = true
        val text = runCatching {
            when (profile?.firmware) {
                FirmwareQuery.PN532_APDU -> send(card, PN532_FIRMWARE).let { it.copyOf(it.size - 2) }.decodeToString()
                FirmwareQuery.ACS_ESCAPE -> control(card, ESCAPE_FIRMWARE).let { r ->
                    // E1 00 00 00 <length> followed by ASCII text.
                    if (r.size > 5 && r[0] == 0xE1.toByte()) r.copyOfRange(5, r.size).decodeToString().trim() else null
                }
                null -> null
            }
        }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
        _info.value = _info.value.copy(firmware = text)
    }

    private fun send(card: PcscCard, apdu: ByteArray): ByteArray {
        val raw = try {
            call { card.transmit(apdu) }
        } catch (e: PcscCardGone) {
            throw LinkLost(e.message ?: "Link lost", e)
        }
        // The ACR122U can answer with no bytes at all when the phone leaves during a command.
        if (raw.size < 2) {
            call { card.disconnect(reset = true) }
            throw LinkLost("Empty response from the reader (the phone left during the command)")
        }
        return raw
    }

    private fun control(card: PcscCard, command: ByteArray): ByteArray = try {
        call { card.control(scardCtlCode(3500), command) }
    } catch (e: PcscCardGone) {
        throw FieldControlRefused("the driver refused the escape command (${e.message})")
    }

    override fun close() {
        // Not on the caller's (UI) thread: a dead smart card service blocks the disconnect.
        lastCard?.let { card -> calls.execute { card.disconnect() } }
        lastCard = null
        _info.value = _info.value.copy(connected = false)
    }

    private inner class Session(private val name: String, val card: PcscCard) : CardSession {
        override val atr: ByteArray = card.atr

        override suspend fun transmit(apdu: ByteArray): ApduResponse = withContext(dispatcher) {
            val start = timeSource.markNow()
            val raw = send(card, apdu)
            ApduResponse.fromBytes(raw, start.elapsedNow())
        }

        override suspend fun reconnect(): CardSession? = withContext(dispatcher) {
            call { card.disconnect(reset = true) }
            if (lastCard !== card) lastCard?.let { old -> call { old.disconnect() } }
            call { api.connect(name) }?.let { fresh ->
                lastCard = fresh
                Session(name, fresh)
            }
        }
    }

    companion object {
        val PN532_FIRMWARE = bytes(0xFF, 0x00, 0x48, 0x00, 0x00)
        val PN532_FIELD_OFF = bytes(0xFF, 0x00, 0x00, 0x00, 0x04, 0xD4, 0x32, 0x01, 0x00)
        val PN532_FIELD_ON = bytes(0xFF, 0x00, 0x00, 0x00, 0x04, 0xD4, 0x32, 0x01, 0x01)
        val PART3_FIELD_OFF = bytes(0xFF, 0xC2, 0x00, 0x00, 0x04, 0x81, 0x00, 0x83, 0x00)
        val PART3_FIELD_ON = bytes(0xFF, 0xC2, 0x00, 0x00, 0x04, 0x84, 0x00, 0x82, 0x00)
        val ESCAPE_FIRMWARE = bytes(0xE0, 0x00, 0x00, 0x18, 0x00)
        val ESCAPE_FIELD_OFF = bytes(0xE0, 0x00, 0x00, 0x25, 0x01, 0x00)
        val ESCAPE_FIELD_ON = bytes(0xE0, 0x00, 0x00, 0x25, 0x01, 0x01)

        private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
    }
}

internal fun ByteArray.hex(): String = joinToString(" ") { "%02X".format(it) }
private fun ByteArray.sw(): Int = ((this[size - 2].toInt() and 0xFF) shl 8) or (this[size - 1].toInt() and 0xFF)
private fun Int.hex4() = "%04X".format(this)
