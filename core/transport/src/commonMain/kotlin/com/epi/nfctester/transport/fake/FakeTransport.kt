package com.epi.nfctester.transport.fake

import com.epi.nfctester.transport.ApduResponse
import com.epi.nfctester.transport.CardSession
import com.epi.nfctester.transport.Capability
import com.epi.nfctester.transport.DeviceInfo
import com.epi.nfctester.transport.FieldControlRefused
import com.epi.nfctester.transport.LinkLost
import com.epi.nfctester.transport.NfcTransport
import com.epi.nfctester.transport.RemovalResult
import com.epi.nfctester.transport.SelfTestResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

/**
 * Transport for tests, UI previews and demo mode. The phone is placed and lifted with [place] and [lift],
 * or automatically with [liftAfterCommands]. Works with virtual time (kotlinx-coroutines-test).
 */
class FakeTransport(
    val card: FakeCard = SimulatedEpiWallet(),
    override val capabilities: Set<Capability> = Capability.entries.toSet(),
    var responseDelay: Duration = 100.milliseconds,
    private val tick: Duration = 1.seconds,
) : NfcTransport {
    private val _info = MutableStateFlow(DeviceInfo(model = "Fake", name = "Fake reader", firmware = "fake-1", fieldMethod = "fake", connected = true))
    override val info: StateFlow<DeviceInfo> = _info.asStateFlow()

    private val _phonePresent = MutableStateFlow(false)
    val phonePresent: StateFlow<Boolean> = _phonePresent.asStateFlow()

    private val _fieldOn = MutableStateFlow(true)
    val fieldOn: StateFlow<Boolean> = _fieldOn.asStateFlow()

    /** Lift the phone automatically after this many commands in a tap (null: never). */
    var liftAfterCommands: Int? = null

    /** The reader refuses field commands. */
    var refuseFieldControl: Boolean = false

    /** First command after a field cycle fails with LinkLost (stale connection, 03-transport.md 3.2 rule 2). */
    var staleAfterFieldCycle: Boolean = false

    private var stale = false
    private var commandsInTap = 0
    private val _log = mutableListOf<Pair<ByteArray, ApduResponse>>()
    val log: List<Pair<ByteArray, ApduResponse>> get() = _log

    fun place() {
        if (!_phonePresent.value) {
            commandsInTap = 0
            card.newSession()
        }
        _phonePresent.value = true
    }

    fun lift() {
        _phonePresent.value = false
    }

    override suspend fun selfTest(): SelfTestResult = SelfTestResult(true, "Fake reader, self test passed")

    override suspend fun awaitCard(timeout: Duration, onTick: (Duration) -> Boolean): CardSession? =
        if (waitFor(timeout, onTick) { it && _fieldOn.value }) Session() else null

    override suspend fun isCardPresent(): Boolean? =
        if (Capability.PRESENCE_WITHOUT_APDU in capabilities) _phonePresent.value else null

    override suspend fun awaitRemoval(timeout: Duration, onTick: (Duration) -> Boolean): RemovalResult {
        if (Capability.PRESENCE_WITHOUT_APDU !in capabilities) return RemovalResult.UNKNOWN
        var skipped = false
        val gone = waitFor(timeout, { remaining -> onTick(remaining).also { if (!it) skipped = true } }) { !it }
        return when {
            gone -> RemovalResult.GONE
            skipped -> RemovalResult.SKIPPED
            else -> RemovalResult.STAYED
        }
    }

    override suspend fun setField(on: Boolean, session: CardSession?) {
        if (Capability.FIELD_CONTROL !in capabilities || refuseFieldControl) {
            throw FieldControlRefused("Fake reader refused the field command")
        }
        if (_fieldOn.value == on) return
        _fieldOn.value = on
        if (on) {
            stale = staleAfterFieldCycle
            if (_phonePresent.value) {
                commandsInTap = 0
                card.newSession()
            }
        }
    }

    override fun close() {
        _info.value = _info.value.copy(connected = false)
    }

    private suspend fun waitFor(timeout: Duration, onTick: (Duration) -> Boolean, condition: (Boolean) -> Boolean): Boolean {
        var remaining = timeout
        while (true) {
            if (condition(_phonePresent.value)) return true
            if (remaining <= Duration.ZERO) return false
            if (!onTick(remaining)) return false
            val step = minOf(tick, remaining)
            val met = withTimeoutOrNull(step) { _phonePresent.first { condition(it) } } != null
            if (met) return true
            remaining -= step
        }
    }

    private inner class Session : CardSession {
        override val atr: ByteArray = byteArrayOf(0x3B, 0x80.toByte(), 0x80.toByte(), 0x01, 0x01)

        override suspend fun transmit(apdu: ByteArray): ApduResponse {
            if (!_phonePresent.value || !_fieldOn.value) throw LinkLost("Phone not on the reader")
            if (stale) throw LinkLost("Card is unpowered (stale connection after field cycle)")
            delay(responseDelay)
            val response = ApduResponse.fromBytes(card.respond(apdu), responseDelay)
            _log += apdu to response
            commandsInTap++
            liftAfterCommands?.let { if (commandsInTap >= it) lift() }
            return response
        }

        override suspend fun reconnect(): CardSession? {
            stale = false
            return if (_phonePresent.value && _fieldOn.value) Session() else null
        }
    }
}
