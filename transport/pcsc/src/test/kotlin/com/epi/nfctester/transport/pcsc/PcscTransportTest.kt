package com.epi.nfctester.transport.pcsc

import com.epi.nfctester.transport.Capability
import com.epi.nfctester.transport.FieldControlRefused
import com.epi.nfctester.transport.LinkLost
import com.epi.nfctester.transport.ReaderMissing
import com.epi.nfctester.transport.RemovalResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

@OptIn(ExperimentalCoroutinesApi::class)
class PcscTransportTest {
    private class FakeCard(val api: FakeApi) : PcscCard {
        override val atr = byteArrayOf(0x3B, 0x8F.toByte())
        override fun transmit(apdu: ByteArray): ByteArray {
            api.sent += apdu.hex()
            if (!api.present) throw PcscCardGone("card removed")
            return api.onTransmit(apdu)
        }
        override fun control(code: Int, command: ByteArray): ByteArray {
            api.controls += command.hex()
            return api.onControl(command)
        }
        override fun disconnect(reset: Boolean) = Unit
    }

    private class FakeApi(var names: List<String>) : PcscApi {
        var present = false
        val sent = mutableListOf<String>()
        val controls = mutableListOf<String>()
        var onTransmit: (ByteArray) -> ByteArray = { byteArrayOf(0x90.toByte(), 0x00) }
        var onControl: (ByteArray) -> ByteArray = { throw PcscCardGone("SCardControl refused") }
        override fun readerNames() = names
        var hang: java.util.concurrent.CountDownLatch? = null
        var resets = 0
        override fun connect(reader: String): PcscCard? {
            hang?.await()
            return if (present && reader in names) FakeCard(this) else null
        }
        override fun reset() { resets++ }
        override fun isCardPresent(reader: String) = present
    }

    private fun TestScope.transport(api: FakeApi) =
        PcscTransport(api, dispatcher = StandardTestDispatcher(testScheduler), timeSource = testScheduler.timeSource)

    @Test
    fun picksTheKnownReaderAndSkipsSamSlots() = runTest {
        val api = FakeApi(listOf("Some Reader", "ACS ACR1552 1S CL Reader SAM", "ACS ACR1552 1S CL Reader PICC"))
        val t = transport(api)
        val info = t.open()
        assertEquals("ACR1552U", info.model)
        assertEquals("ACS ACR1552 1S CL Reader PICC", info.name)
        assertTrue(Capability.FIELD_CONTROL in t.capabilities)
    }

    @Test
    fun uTrustRunsWithTheGenericProfileForNow() {
        assertEquals("uTrust 3700 F", ReaderProfile.forName("Identiv uTrust 3700 F CL Reader")!!.model)
        assertTrue(Capability.FIELD_CONTROL !in ReaderProfile.UTRUST_3700F.capabilities)
        assertTrue(Capability.PRESENCE_WITHOUT_APDU in ReaderProfile.UTRUST_3700F.capabilities)
    }

    @Test
    fun noReaderGivesATesterFacingMessage() = runTest {
        val e = assertFailsWith<ReaderMissing> { transport(FakeApi(emptyList())).open() }
        assertTrue("ACS macOS driver" in e.message!!)
    }

    @Test
    fun acr122uUsesPn532AndReadsFirmware() = runTest {
        val api = FakeApi(listOf("ACS ACR122U PICC Interface")).apply {
            present = true
            onTransmit = { apdu -> if (apdu.hex() == "FF 00 48 00 00") "ACR122U215".encodeToByteArray() + byteArrayOf(0x90.toByte(), 0) else byteArrayOf(0x90.toByte(), 0) }
        }
        val t = transport(api)
        val session = assertNotNull(t.awaitCard(5.seconds))
        assertEquals("ACR122U215", t.info.value.firmware)
        t.setField(false, session)
        t.setField(true, session)
        assertEquals(listOf("FF 00 48 00 00", "FF 00 00 00 04 D4 32 01 00", "FF 00 00 00 04 D4 32 01 01"), api.sent)
        assertEquals("PN532 command", t.info.value.fieldMethod)
    }

    @Test
    fun acr1552uFallsBackToEscapeAndRemembersIt() = runTest {
        val api = FakeApi(listOf("ACS ACR1552 1S CL Reader PICC")).apply {
            present = true
            onTransmit = { apdu -> if (apdu[1] == 0xC2.toByte()) byteArrayOf(0x6A, 0x81.toByte()) else byteArrayOf(0x90.toByte(), 0) }
            onControl = { byteArrayOf(0xE1.toByte(), 0, 0, 0, 1, 0) }
        }
        val t = transport(api)
        val session = t.awaitCard(5.seconds)
        t.setField(false, session)
        assertEquals("escape command", t.info.value.fieldMethod)
        api.sent.clear()
        t.setField(true, session)
        assertTrue(api.sent.isEmpty(), "Part 3 must not be tried again once escape worked")
    }

    @Test
    fun refusedFieldControlIsNotALostLink() = runTest {
        val api = FakeApi(listOf("ACS ACR1552 1S CL Reader PICC")).apply {
            present = true
            onTransmit = { byteArrayOf(0x6A, 0x81.toByte()) }
        }
        val t = transport(api)
        val session = t.awaitCard(5.seconds)
        val e = assertFailsWith<FieldControlRefused> { t.setField(false, session) }
        assertTrue("Part 3" in e.message!! && "escape" in e.message!!)
    }

    @Test
    fun transmitOnAGoneCardIsLinkLost() = runTest {
        val api = FakeApi(listOf("ACS ACR122U PICC Interface")).apply { present = true }
        val session = transport(api).awaitCard(5.seconds)!!
        api.present = false
        assertFailsWith<LinkLost> { session.transmit(byteArrayOf(0, 0xA4.toByte(), 4, 0, 0)) }
    }

    @Test
    fun emptyResponseIsLinkLost() = runTest {
        val api = FakeApi(listOf("ACS ACR122U PICC Interface")).apply { present = true }
        val session = transport(api).awaitCard(5.seconds)!!
        api.onTransmit = { ByteArray(0) }
        assertFailsWith<LinkLost> { session.transmit(byteArrayOf(0, 0xA4.toByte(), 4, 0, 0)) }
    }

    @Test
    fun awaitCardTimesOutSkipsAndNoticesUnplug() = runTest {
        val api = FakeApi(listOf("ACS ACR122U PICC Interface"))
        val t = transport(api)
        assertNull(t.awaitCard(3.seconds))
        assertNull(t.awaitCard(30.seconds) { false })
        api.names = emptyList()
        assertFailsWith<ReaderMissing> { t.awaitCard(30.seconds) }
    }

    @Test
    fun removalIsDetectedWithoutSendingAnything() = runTest {
        val api = FakeApi(listOf("ACS ACR122U PICC Interface")).apply { present = true }
        val t = transport(api)
        t.awaitCard(1.seconds)
        api.sent.clear()
        assertEquals(RemovalResult.STAYED, t.awaitRemoval(2.seconds))
        assertEquals(RemovalResult.SKIPPED, t.awaitRemoval(5.seconds) { false })
        api.present = false
        assertEquals(RemovalResult.GONE, t.awaitRemoval(5.seconds))
        assertTrue(api.sent.isEmpty())
    }

    @Test
    fun aHungPcscCallEndsWithReaderMissingAndTheNextCallWorks() = runTest {
        val api = FakeApi(listOf("ACS ACR122U PICC Interface")).apply { present = true; hang = java.util.concurrent.CountDownLatch(1) }
        val t = PcscTransport(api, dispatcher = StandardTestDispatcher(testScheduler), timeSource = testScheduler.timeSource, callTimeout = 200.milliseconds)
        val e = assertFailsWith<ReaderMissing> { t.awaitCard(5.seconds) }
        assertTrue("stopped responding" in e.message!!)
        api.hang = null
        assertNotNull(t.awaitCard(5.seconds))
        assertEquals(1, api.resets)
    }

    @Test
    fun controlCodeMatchesPcscLiteAndWindows() {
        assertEquals(0x42000000 + 3500, scardCtlCode(3500, "Mac OS X"))
        assertEquals(0x00310000 + 3500 * 4, scardCtlCode(3500, "Windows 11"))
    }
}
