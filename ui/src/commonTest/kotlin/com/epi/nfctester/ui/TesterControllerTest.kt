package com.epi.nfctester.ui

import com.epi.nfctester.scenario.BundledScenarios
import com.epi.nfctester.scenario.LoadResult
import com.epi.nfctester.trace.RunStatus
import com.epi.nfctester.trace.SessionJson
import com.epi.nfctester.trace.Verdict
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class TesterControllerTest {
    private class MemoryStore : ReportStore {
        val files = mutableMapOf<String, String>()
        override val location = "memory"
        override fun save(baseName: String, sessionJson: String, markdown: String): String {
            files["$baseName.nfcsession.json"] = sessionJson
            files["$baseName.md"] = markdown
            return "$baseName.md"
        }
    }

    private fun scenario(id: String) =
        BundledScenarios.load().filterIsInstance<LoadResult.Loaded>().first { it.scenario.id == id }.scenario

    @Test
    fun demoRunIsAnsweredAndSavedToTheReport() = runTest {
        val store = MemoryStore()
        val controller = TesterController(PlatformInfo.DESKTOP.copy(reports = store), backgroundScope)
        controller.details = SessionDetails(tester = "Rob M")
        testScheduler.advanceUntilIdle()

        controller.start(scenario("happy-path"), emptyMap())
        val run = assertNotNull(controller.active)
        run.job!!.join()

        val result = assertNotNull(run.result)
        assertEquals(RunStatus.COMPLETED, result.status)
        assertTrue(result.problems.isEmpty(), result.problems.toString())

        controller.answer(run, 0, "success")
        controller.save(run)

        assertEquals(Verdict.PASS, run.saved?.verdict)
        val json = store.files.entries.single { it.key.endsWith(".nfcsession.json") }
        assertTrue(json.key.endsWith("-rob-m.nfcsession.json"), json.key)
        assertEquals("Rob M", SessionJson.decode(json.value).session.tester)
        assertTrue(store.files.values.any { "| PASS |" in it || "PASS" in it })
    }

    @Test
    fun stopMarksTheRunCancelled() = runTest {
        val controller = TesterController(PlatformInfo.DESKTOP, backgroundScope)
        controller.autoPhone = false
        testScheduler.advanceUntilIdle()

        controller.start(scenario("happy-path"), emptyMap())
        val run = assertNotNull(controller.active)
        testScheduler.advanceTimeBy(5_000)
        controller.stop()
        run.job!!.join()

        assertEquals(RunStatus.CANCELLED, run.result?.status)
        controller.answer(run, 0, "nothing")
        controller.save(run)
        assertEquals(Verdict.NOT_RUN, run.saved?.verdict)
    }

    @Test
    fun runAgainStartsAFreshRunOfTheSameScenario() = runTest {
        val controller = TesterController(PlatformInfo.DESKTOP, backgroundScope)
        testScheduler.advanceUntilIdle()
        controller.start(scenario("happy-path"), emptyMap())
        val first = assertNotNull(controller.active)
        first.job!!.join()

        controller.runAgain()
        val second = assertNotNull(controller.active)
        assertTrue(second !== first)
        assertEquals("happy-path", second.scenario.id)
        second.job!!.join()
        assertEquals(RunStatus.COMPLETED, second.result?.status)
    }

    @Test
    fun restartDropsTheRunInProgressAndStartsAgain() = runTest {
        val controller = TesterController(PlatformInfo.DESKTOP, backgroundScope)
        controller.autoPhone = false
        testScheduler.advanceUntilIdle()
        controller.start(scenario("happy-path"), emptyMap())
        val first = assertNotNull(controller.active)
        testScheduler.advanceTimeBy(5_000)

        controller.restart()
        first.job!!.join()
        testScheduler.advanceTimeBy(100)
        val second = assertNotNull(controller.active)
        assertTrue(second !== first)
        assertTrue(controller.running)
        controller.stop()
    }
}
