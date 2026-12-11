package com.epi.nfctester.ui

import com.epi.nfctester.transport.fake.FakeTransport
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class HardwareCheckTest {
    @Test
    fun fullCheckWithAPhoneThatIsLiftedAndPlacedAgain() = runTest {
        val t = FakeTransport()
        val check = HardwareCheck(backgroundScope)
        t.place()
        check.start(t)
        testScheduler.advanceTimeBy(10_000)
        assertEquals("Lift the phone now, then keep it away.", check.prompt)
        t.lift()
        testScheduler.advanceTimeBy(2_000)
        t.place()
        testScheduler.advanceTimeBy(5_000)

        val byTitle = check.lines.associate { it.title to it.status }
        assertEquals(HardwareCheck.Status.OK, byTitle["Phone detected"])
        assertEquals(HardwareCheck.Status.OK, byTitle["Link stability"])
        assertEquals(HardwareCheck.Status.INFO, byTitle["5 s of silence"])
        assertEquals(HardwareCheck.Status.OK, byTitle["Lift without commands"])
        assertEquals(HardwareCheck.Status.OK, byTitle["Second tap"])
        assertEquals(false, check.running)
    }

    @Test
    fun noPhoneFailsAfterTheWait() = runTest {
        val check = HardwareCheck(backgroundScope)
        check.start(FakeTransport())
        testScheduler.advanceTimeBy(61_000)
        assertEquals(HardwareCheck.Status.FAIL, check.lines.single().status)
    }
}
