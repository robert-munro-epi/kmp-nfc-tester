package com.epi.nfctester.transport

import kotlinx.coroutines.flow.StateFlow
import kotlin.time.Duration

/**
 * Talks to the phone under test (03-transport.md section 1). Implementations hold all hardware rules.
 * All calls must come from one coroutine context (PC/SC handles must not be shared across threads).
 */
interface NfcTransport {
    val info: StateFlow<DeviceInfo>
    val capabilities: Set<Capability>

    /** Needs any card on the reader. */
    suspend fun selfTest(): SelfTestResult

    /**
     * Waits for a phone. [onTick] gets the remaining time about once a second and returns false to skip.
     * Returns null on timeout or skip.
     */
    suspend fun awaitCard(timeout: Duration, onTick: (remaining: Duration) -> Boolean = { true }): CardSession?

    /** Sends nothing to the phone. Null when the transport cannot tell. */
    suspend fun isCardPresent(): Boolean?

    /** Waits for the phone to leave without sending anything. [onTick] as in [awaitCard]. */
    suspend fun awaitRemoval(timeout: Duration, onTick: (remaining: Duration) -> Boolean = { true }): RemovalResult

    /** Throws [FieldControlRefused] or [LinkLost]. */
    suspend fun setField(on: Boolean, session: CardSession?)

    fun close()
}

interface CardSession {
    /** PC/SC ATR, or historical bytes / higher layer response on Android. */
    val atr: ByteArray?

    /** Throws [LinkLost]. */
    suspend fun transmit(apdu: ByteArray): ApduResponse

    /** Null if the phone is gone. */
    suspend fun reconnect(): CardSession?
}

class ApduResponse(val data: ByteArray, val sw: Int, val duration: Duration) {
    val sw1: Int get() = sw shr 8
    val sw2: Int get() = sw and 0xFF

    /** Data followed by SW1 SW2. */
    val bytes: ByteArray get() = data + byteArrayOf(sw1.toByte(), sw2.toByte())

    companion object {
        /** Splits a raw response (data plus SW1 SW2). */
        fun fromBytes(raw: ByteArray, duration: Duration): ApduResponse {
            require(raw.size >= 2) { "Response shorter than a status word" }
            val sw = ((raw[raw.size - 2].toInt() and 0xFF) shl 8) or (raw[raw.size - 1].toInt() and 0xFF)
            return ApduResponse(raw.copyOfRange(0, raw.size - 2), sw, duration)
        }
    }
}

enum class Capability {
    TRANSMIT,
    PRESENCE_WITHOUT_APDU,
    FIELD_CONTROL,
    READER_IDLE,
    FIRMWARE_INFO,
    ESCAPE_COMMANDS,
}

enum class RemovalResult { GONE, STAYED, SKIPPED, UNKNOWN }

data class DeviceInfo(
    val model: String? = null,
    val name: String? = null,
    val firmware: String? = null,
    val fieldMethod: String? = null,
    val connected: Boolean = false,
    val nfcEnabled: Boolean? = null,
)

data class SelfTestResult(val passed: Boolean, val message: String)

open class TransportException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** The phone is gone or the connection dropped. */
class LinkLost(message: String = "Link lost", cause: Throwable? = null) : TransportException(message, cause)

/** The reader refused a field command. Not a lost link. */
class FieldControlRefused(message: String) : TransportException(message)

/** The reader was unplugged. */
class ReaderMissing(message: String) : TransportException(message)

/** A reader setting the tester can change to experiment, for example during the range test. */
class ReaderTuning(
    val id: String,
    val label: String,
    /** Option id to tester facing label. */
    val options: List<Pair<String, String>>,
    val current: () -> String,
    val set: (String) -> Unit,
)

/** Implemented by transports with settings worth experimenting with (03-transport.md section 4.6). */
interface TunableReader {
    val tunings: List<ReaderTuning>
}
