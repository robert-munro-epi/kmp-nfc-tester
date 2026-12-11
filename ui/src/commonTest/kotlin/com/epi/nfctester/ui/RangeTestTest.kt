package com.epi.nfctester.ui

import com.epi.nfctester.transport.fake.FakeTransport
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RangeTestTest {
    @Test
    fun countsDropsAndTimesTheReconnect() = runTest {
        val t = FakeTransport()
        val range = RangeTest(backgroundScope, testScheduler.timeSource)
        range.start(t)
        t.place()
        testScheduler.advanceTimeBy(3_000)
        assertEquals(RangeTest.Level.STRONG, range.stats.level)
        assertTrue(range.stats.answered > 10)

        t.lift()
        testScheduler.advanceTimeBy(1_500)
        assertEquals(RangeTest.Level.NONE, range.stats.level)
        assertEquals(1, range.stats.drops)
        assertTrue(range.stats.longestUptimeMs >= 2_500)

        t.place()
        testScheduler.advanceTimeBy(1_000)
        assertTrue(range.stats.linkUp)
        assertTrue(range.stats.lastReconnectMs!! >= 1_000)
        range.stop()
    }

    @Test
    fun slowAnswersLowerTheMeter() {
        val fast = RangeTest.Stats(linkUp = true, lastMs = 30, recentRate = 1.0)
        val slow = fast.copy(lastMs = 400)
        val lossy = fast.copy(recentRate = 0.4)
        assertEquals(RangeTest.Level.STRONG, fast.level)
        assertEquals(RangeTest.Level.WEAK, slow.level)
        assertEquals(RangeTest.Level.WEAK, lossy.level)
    }
}
