package com.epi.nfctester.transport

import com.epi.nfctester.emv.AidSelection
import com.epi.nfctester.emv.CardState
import com.epi.nfctester.emv.Commands
import com.epi.nfctester.emv.CryptogramType
import com.epi.nfctester.emv.Dol
import com.epi.nfctester.emv.GenerateAcResponse
import com.epi.nfctester.emv.TerminalData
import com.epi.nfctester.emv.WalletFlag
import com.epi.nfctester.emv.hexToBytes
import com.epi.nfctester.transport.fake.FakeTransport
import com.epi.nfctester.transport.fake.SimulatedEpiWallet
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class FakeTransportTest {
    private suspend fun fullPayment(session: CardSession): List<ApduResponse> {
        val state = CardState()
        val terminal = TerminalData()
        val responses = mutableListOf<ApduResponse>()
        suspend fun send(apdu: ByteArray) = session.transmit(apdu).also {
            state.absorb(apdu, it.data, it.sw)
            responses += it
        }
        send(Commands.selectPpse())
        send(Commands.select(AidSelection.choose(state.aids)!!.aid))
        send(Commands.gpo(Dol.build(state.pdol!!, terminal).data))
        com.epi.nfctester.emv.Afl.records(state.afl!!).forEach { send(it.command) }
        send(Commands.generateAc(Dol.build(state.cdol1!!, terminal).data))
        return responses
    }

    @Test
    fun happyWalletCompletesAPayment() = runTest {
        val transport = FakeTransport()
        transport.place()
        val session = assertNotNull(transport.awaitCard(5.seconds))
        val responses = fullPayment(session)
        assertEquals(List(responses.size) { 0x9000 }, responses.map { it.sw })
        assertEquals(CryptogramType.ARQC, GenerateAcResponse.parse(responses.last().data)?.cryptogramType)
    }

    @Test
    fun cdcvmProfileRefusesWithFlag() = runTest {
        val transport = FakeTransport(SimulatedEpiWallet(SimulatedEpiWallet.Profile.CDCVM_REQUIRED))
        transport.place()
        val gac = GenerateAcResponse.parse(fullPayment(transport.awaitCard(5.seconds)!!).last().data)!!
        assertEquals(CryptogramType.AAC, gac.cryptogramType)
        assertEquals(listOf(WalletFlag.CDCVM_REQUIRED), gac.walletFlags)
    }

    @Test
    fun sessionIsDeadAfter6985() = runTest {
        val transport = FakeTransport()
        transport.place()
        val session = transport.awaitCard(5.seconds)!!
        assertEquals(0x9000, session.transmit(Commands.selectPpse()).sw)
        assertEquals(0x6985, session.transmit("00B2011400".hexToBytes()).sw)
        assertEquals(0x6985, session.transmit(Commands.selectPpse()).sw)
    }

    @Test
    fun badCommandsGiveTheRecordedStatusWords() = runTest {
        val transport = FakeTransport()
        transport.place()
        val session = transport.awaitCard(5.seconds)!!
        assertEquals(0x6A82, session.transmit("00A4040007A000000000DEAD00".hexToBytes()).sw)
        assertEquals(0x9000, session.transmit("00A4040007A000000042601000".hexToBytes()).sw)
        assertEquals(0x6700, session.transmit("80A80000028300".hexToBytes()).sw)
        assertEquals(0x6D00, session.transmit("00FF000000".hexToBytes()).sw)
        assertEquals(0x6E00, session.transmit("A0A4040000".hexToBytes()).sw)
    }

    @Test
    fun secondGenerateAcReplaysTheFirstAnswer() = runTest {
        val transport = FakeTransport()
        transport.place()
        val session = transport.awaitCard(5.seconds)!!
        val first = fullPayment(session).last()
        val again = session.transmit(Commands.generateAc(ByteArray(56)))
        assertContentEquals(first.bytes, again.bytes)
    }

    @Test
    fun awaitCardTimesOutAndCanBeSkipped() = runTest {
        val transport = FakeTransport()
        assertNull(transport.awaitCard(3.seconds))
        var ticks = 0
        assertNull(transport.awaitCard(60.seconds) { ++ticks < 2 })
        assertEquals(2, ticks)
    }

    @Test
    fun awaitCardReturnsWhenPhoneIsPlacedLater() = runTest {
        val transport = FakeTransport()
        launch {
            advanceTimeBy(2500)
            transport.place()
        }
        assertNotNull(transport.awaitCard(10.seconds))
    }

    @Test
    fun liftDetectionWithoutApdu() = runTest {
        val transport = FakeTransport()
        transport.place()
        transport.awaitCard(5.seconds)
        assertEquals(RemovalResult.STAYED, transport.awaitRemoval(2.seconds))
        launch {
            advanceTimeBy(1500)
            transport.lift()
        }
        assertEquals(RemovalResult.GONE, transport.awaitRemoval(10.seconds))
        assertEquals(false, transport.isCardPresent())
    }

    @Test
    fun sendUntilLiftStopsWithLinkLost() = runTest {
        val transport = FakeTransport()
        transport.liftAfterCommands = 3
        transport.place()
        val session = transport.awaitCard(5.seconds)!!
        repeat(3) { session.transmit(Commands.selectPpse()) }
        assertFailsWith<LinkLost> { session.transmit(Commands.selectPpse()) }
    }

    @Test
    fun staleConnectionAfterFieldCycleNeedsOneReconnect() = runTest {
        val transport = FakeTransport()
        transport.staleAfterFieldCycle = true
        transport.place()
        val session = transport.awaitCard(5.seconds)!!
        transport.setField(false, session)
        transport.setField(true, session)
        assertFailsWith<LinkLost> { session.transmit(Commands.selectPpse()) }
        val again = assertNotNull(session.reconnect())
        assertEquals(0x9000, again.transmit(Commands.selectPpse()).sw)
    }

    @Test
    fun fieldControlRefused() = runTest {
        val transport = FakeTransport(capabilities = setOf(Capability.TRANSMIT))
        assertFailsWith<FieldControlRefused> { transport.setField(false, null) }
        assertNull(transport.isCardPresent())
        assertEquals(RemovalResult.UNKNOWN, transport.awaitRemoval(1.seconds))
    }
}
