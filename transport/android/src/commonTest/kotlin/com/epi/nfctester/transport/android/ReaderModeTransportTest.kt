package com.epi.nfctester.transport.android

import com.epi.nfctester.transport.Capability
import com.epi.nfctester.transport.FieldControlRefused
import com.epi.nfctester.transport.LinkLost
import com.epi.nfctester.transport.ReaderMissing
import com.epi.nfctester.transport.RemovalResult
import kotlinx.coroutines.async
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

class ReaderModeTransportTest {
    private class FakeLink(var connected: Boolean = true) : IsoLink {
        override val atr = byteArrayOf(0x80.toByte())
        override val maxTransceiveLength = 261
        override val isConnected get() = connected
        var closed = false
        override fun transceive(apdu: ByteArray): ByteArray {
            if (!connected) throw LinkLost("gone")
            return byteArrayOf(0x6F, 0x00, 0x90.toByte(), 0x00)
        }
        override fun close() {
            closed = true
        }
    }

    private class FakeHost(override var nfcEnabled: Boolean? = true) : ReaderModeHost {
        override val model = "Test phone"
        var sink: ((IsoLink) -> Unit)? = null
        override fun enable(onLink: (IsoLink) -> Unit) {
            sink = onLink
        }
        override fun disable() {
            sink = null
        }
    }

    private fun transport(host: FakeHost, scheduler: TestCoroutineScheduler) =
        ReaderModeTransport(host, dispatcher = StandardTestDispatcher(scheduler), timeSource = scheduler.timeSource)

    @Test
    fun readerModeStaysOnFromOpenToClose() = runTest {
        val host = FakeHost()
        val t = transport(host, testScheduler)
        assertNull(host.sink)
        t.open()
        assertNotNull(host.sink, "reader mode is on once connected, so Android's own scan never talks to the phone")
        val link = FakeLink()
        val found = backgroundScope.async { t.awaitCard(10.seconds) }
        testScheduler.advanceTimeBy(500)
        assertNotNull(host.sink).invoke(link)
        val session = assertNotNull(found.await())
        assertEquals(0x9000, session.transmit(ReaderModeTransport.SELECT_PPSE).sw)
        assertEquals(true, t.isCardPresent())

        link.connected = false
        assertEquals(RemovalResult.GONE, t.awaitRemoval(5.seconds))
        assertNotNull(host.sink, "reader mode stays on after the lift")
        assertTrue(link.closed)
        assertFailsWith<LinkLost> { session.transmit(ReaderModeTransport.SELECT_PPSE) }
        t.close()
        assertNull(host.sink)
    }

    @Test
    fun skipsLinksThatAreAlreadyGoneAndTimesOut() = runTest {
        val host = FakeHost()
        val t = transport(host, testScheduler)
        val found = backgroundScope.async { t.awaitCard(3.seconds) }
        testScheduler.advanceTimeBy(100)
        val stale = FakeLink(connected = false)
        host.sink!!(stale)
        assertNull(found.await())
        assertTrue(stale.closed)
    }

    @Test
    fun lostLinkMeansTheNextTapWaitsForANewPhone() = runTest {
        val host = FakeHost()
        val t = transport(host, testScheduler)
        val first = FakeLink()
        val a = backgroundScope.async { t.awaitCard(5.seconds) }
        testScheduler.advanceTimeBy(100)
        host.sink!!(first)
        val s1 = a.await()!!
        first.connected = false
        assertFailsWith<LinkLost> { s1.transmit(ReaderModeTransport.SELECT_PPSE) }
        assertNull(s1.reconnect())
        assertEquals(false, t.isCardPresent())

        val second = FakeLink()
        val b = backgroundScope.async { t.awaitCard(5.seconds) }
        testScheduler.advanceTimeBy(100)
        host.sink!!(second)
        val s2 = b.await()!!
        assertEquals(0x9000, s2.transmit(ReaderModeTransport.SELECT_PPSE).sw)
        assertSame(s2, s2.reconnect())
    }

    @Test
    fun stayedAndNoFieldControl() = runTest {
        val host = FakeHost()
        val t = transport(host, testScheduler)
        val a = backgroundScope.async { t.awaitCard(5.seconds) }
        testScheduler.advanceTimeBy(100)
        host.sink!!(FakeLink())
        a.await()!!
        assertEquals(RemovalResult.STAYED, t.awaitRemoval(2.seconds))
        assertFailsWith<FieldControlRefused> { t.setField(false, null) }
    }

    @Test
    fun nfcOffIsReported() = runTest {
        val t = transport(FakeHost(nfcEnabled = false), testScheduler)
        assertFailsWith<ReaderMissing> { t.open() }
    }

    @Test
    fun withoutPresenceCheckTheRunnerFallsBack() = runTest {
        val t = ReaderModeTransport(FakeHost(), presenceWithoutApdu = false, dispatcher = StandardTestDispatcher(testScheduler), timeSource = testScheduler.timeSource)
        assertNull(t.isCardPresent())
        assertEquals(RemovalResult.UNKNOWN, t.awaitRemoval(1.seconds))
        assertFalse(Capability.PRESENCE_WITHOUT_APDU in t.capabilities)
    }
}
