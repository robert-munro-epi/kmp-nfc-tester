package com.epi.nfctester.transport

import com.epi.nfctester.emv.toHex
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.time.Duration

/** One command and its recorded answer, from a saved trace. */
class RecordedExchange(val command: ByteArray, val response: ApduResponse)

/**
 * Replays a saved trace (03-transport.md section 5). Each command gets the next unused recorded answer for
 * a matching command, or the last one if all were used. GPO and GENERATE AC match on header and length
 * only, because their data holds the terminal's date, time and random number. No match gives SW 6F00 and
 * a note in [notes]. The phone is always present.
 */
class ReplayTransport(
    private val exchanges: List<RecordedExchange>,
    private val replayDelays: Boolean = false,
) : NfcTransport {
    private val _info = MutableStateFlow(DeviceInfo(model = "Replay", name = "Replay of a saved trace", connected = true))
    override val info: StateFlow<DeviceInfo> = _info.asStateFlow()
    override val capabilities: Set<Capability> =
        setOf(Capability.TRANSMIT, Capability.PRESENCE_WITHOUT_APDU, Capability.FIELD_CONTROL, Capability.READER_IDLE)

    private val used = BooleanArray(exchanges.size)
    private val _notes = mutableListOf<String>()
    val notes: List<String> get() = _notes

    override suspend fun selfTest() = SelfTestResult(true, "Replay, nothing to test")

    override suspend fun awaitCard(timeout: Duration, onTick: (Duration) -> Boolean): CardSession = Session()

    override suspend fun isCardPresent(): Boolean = true

    override suspend fun awaitRemoval(timeout: Duration, onTick: (Duration) -> Boolean) = RemovalResult.GONE

    override suspend fun setField(on: Boolean, session: CardSession?) = Unit

    override fun close() = Unit

    fun answer(apdu: ByteArray): ApduResponse {
        val candidates = exchanges.indices.filter { matches(exchanges[it].command, apdu) }
        val index = candidates.firstOrNull { !used[it] } ?: candidates.lastOrNull()
        if (index == null) {
            _notes += "No recorded answer for ${apdu.toHex(" ")}"
            return ApduResponse(ByteArray(0), 0x6F00, Duration.ZERO)
        }
        used[index] = true
        return exchanges[index].response
    }

    private fun matches(recorded: ByteArray, sent: ByteArray): Boolean {
        if (recorded.size < 4 || sent.size < 4) return recorded.contentEquals(sent)
        val ins = sent[1].toInt() and 0xFF
        val terminalData = sent[0] == 0x80.toByte() && (ins == 0xA8 || ins == 0xAE)
        return if (terminalData) {
            recorded.size == sent.size && (0 until 4).all { recorded[it] == sent[it] }
        } else {
            recorded.contentEquals(sent)
        }
    }

    private inner class Session : CardSession {
        override val atr: ByteArray? = null

        override suspend fun transmit(apdu: ByteArray): ApduResponse {
            val response = answer(apdu)
            if (replayDelays) delay(response.duration)
            return response
        }

        override suspend fun reconnect(): CardSession = Session()
    }
}
