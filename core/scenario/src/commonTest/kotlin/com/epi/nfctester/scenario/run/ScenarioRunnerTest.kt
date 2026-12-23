package com.epi.nfctester.scenario.run

import com.epi.nfctester.scenario.BundledScenarios
import com.epi.nfctester.scenario.LoadResult
import com.epi.nfctester.scenario.Scenario
import com.epi.nfctester.scenario.ScenarioSequence
import com.epi.nfctester.scenario.SequenceJoin
import com.epi.nfctester.emv.DolEdit
import com.epi.nfctester.emv.hexToBytes
import com.epi.nfctester.scenario.StepOp
import com.epi.nfctester.trace.BreakpointAction
import com.epi.nfctester.trace.LiftResult
import com.epi.nfctester.trace.RunMode
import com.epi.nfctester.trace.RunStatus
import com.epi.nfctester.trace.TraceEvent
import com.epi.nfctester.trace.Verdict
import com.epi.nfctester.transport.Capability
import com.epi.nfctester.transport.fake.FakeTransport
import com.epi.nfctester.transport.fake.SimulatedEpiWallet
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ScenarioRunnerTest {
    private val scenarios = BundledScenarios.load().filterIsInstance<LoadResult.Loaded>().associate { it.scenario.id to it.scenario }
    private val definitions = BundledScenarios.outcomes()

    /** A tester that places the phone when asked and lifts it when asked. [skipWaits] skips every countdown wait. */
    private fun CoroutineScope.tester(runner: ScenarioRunner, fake: FakeTransport, lift: Boolean = true, skipWaits: Boolean = false) = launch {
        runner.status.collect { s ->
            when (s) {
                is RunnerStatus.WaitingForPhone -> fake.place()
                is RunnerStatus.Lifting -> if (lift) fake.lift()
                is RunnerStatus.Waiting -> if (skipWaits) runner.skip()
                else -> Unit
            }
        }
    }

    private suspend fun TestScope.run(
        id: String,
        fake: FakeTransport = FakeTransport(),
        lift: Boolean = true,
        skipWaits: Boolean = false,
        parameters: Map<String, JsonPrimitive> = emptyMap(),
    ): RunResult {
        val runner = ScenarioRunner(fake, scenarios.getValue(id), parameters, timeSource = testScheduler.timeSource)
        val job = backgroundScope.tester(runner, fake, lift, skipWaits)
        return runner.run().also { job.cancel() }
    }

    private fun RunResult.apdus() = events.mapNotNull { it.event as? TraceEvent.Apdu }
    private fun RunResult.lifts() = events.mapNotNull { it.event as? TraceEvent.Lift }

    private fun verdict(id: String, result: RunResult, vararg answers: String): Verdict {
        val outcomes = RunAssembler.questions(scenarios.getValue(id), definitions)
            .mapIndexed { i, o -> RunAssembler.answer(o, answers.getOrNull(i), definitions, "now") }
        return Verdicts.of(result, outcomes)
    }

    @Test
    fun happyPathRunsTheFullTransactionAndEndsWithALift() = runTest {
        val result = run("happy-path")
        assertEquals(RunStatus.COMPLETED, result.status)
        assertEquals(emptyList(), result.problems)
        val labels = result.apdus().map { it.label }
        assertEquals("SELECT PPSE", labels.first())
        assertTrue(labels.any { it.startsWith("SELECT AID A0000000") }, labels.toString())
        assertTrue(labels.any { it.startsWith("READ RECORD") }, labels.toString())
        assertTrue(labels.last().startsWith("GENERATE AC"), labels.toString())
        assertEquals(LiftResult.GONE, result.lifts().single().result)
        assertEquals(Verdict.PASS, verdict("happy-path", result, "success"))
        assertEquals(Verdict.FAIL, verdict("happy-path", result, "generic_error"))
        assertEquals(Verdict.NOT_RUN, verdict("happy-path", result))
    }

    @Test
    fun skippingTheLiftGoesOnWithoutAFieldCycle() = runTest {
        val fake = FakeTransport()
        val runner = ScenarioRunner(fake, scenarios.getValue("happy-path"), timeSource = testScheduler.timeSource)
        val job = backgroundScope.launch {
            runner.status.collect { s ->
                when (s) {
                    is RunnerStatus.WaitingForPhone -> fake.place()
                    is RunnerStatus.Lifting -> runner.skip()
                    else -> Unit
                }
            }
        }
        val result = runner.run().also { job.cancel() }
        assertEquals(RunStatus.COMPLETED, result.status)
        assertEquals(LiftResult.SKIPPED, result.lifts().single().result)
        assertTrue(result.events.none { it.event is TraceEvent.Field }, result.events.toString())
    }

    @Test
    fun aSequenceJoinedByFieldOffRunsWithoutALiftBetween() = runTest {
        val happy = scenarios.getValue("happy-path")
        val seq = ScenarioSequence.compose(listOf(happy, happy), gapMs = 200, askBetween = true, join = SequenceJoin.FIELD_OFF)
        val fake = FakeTransport()
        val runner = ScenarioRunner(fake, seq, timeSource = testScheduler.timeSource)
        val job = backgroundScope.tester(runner, fake)
        val result = runner.run().also { job.cancel() }
        assertEquals(RunStatus.COMPLETED, result.status)
        assertEquals(LiftResult.GONE, result.lifts().single().result)
        assertEquals(listOf(false, true), result.events.mapNotNull { (it.event as? TraceEvent.Field)?.on })
        assertEquals(2, result.apdus().count { it.label.startsWith("GENERATE AC") })
    }

    @Test
    fun onlineOnlyVariantChangesOnlyTheGenerateAcTerminalType() = runTest {
        // CDOL1 data: 9F35 is byte 29 (after the 5 byte command header). PDOL data: 9F35 is byte 17 of the GPO.
        suspend fun hex(id: String, label: String) = run(id).apdus().last { it.label.startsWith(label) }.command.replace(" ", "").uppercase()
        assertEquals("22", hex("happy-path", "GENERATE AC").substring(68, 70))
        val gac = hex("happy-path-online-only", "GENERATE AC")
        assertEquals("80AE8000" to "21", gac.take(8) to gac.substring(68, 70))
        assertEquals("22", hex("happy-path-online-only", "GPO").substring(34, 36))
    }

    @Test
    fun everyBundledScenarioFinishesAgainstTheSimulatedWallet() = runTest {
        for (id in scenarios.keys) {
            val result = run(id, FakeTransport(SimulatedEpiWallet(SimulatedEpiWallet.Profile.CDCVM_REQUIRED.takeIf { id == "wallet-action-required" } ?: SimulatedEpiWallet.Profile.HAPPY)))
            assertTrue(result.status in setOf(RunStatus.COMPLETED, RunStatus.LINK_LOST, RunStatus.NOT_LIFTED), "$id: ${result.status}")
            assertEquals(scenarios.getValue(id).taps.isNotEmpty(), result.apdus().isNotEmpty(), id)
        }
    }

    @Test
    fun aScenarioWithoutTapsOnlyWaits() = runTest {
        val result = run("timeout")
        assertEquals(RunStatus.COMPLETED, result.status)
        assertEquals(75_000, result.events.mapNotNull { it.event as? TraceEvent.Wait }.single().plannedMs)
        assertEquals(Verdict.PASS, verdict("timeout", result, scenarios.getValue("timeout").outcomes.single().expected))
    }

    @Test
    fun cardRemovalSendsUntilThePhoneLeaves() = runTest {
        val fake = FakeTransport().apply { liftAfterCommands = 6 }
        val result = run("card-removal", fake)
        assertEquals(RunStatus.LINK_LOST, result.status)
        val lift = result.lifts().single()
        assertEquals(LiftResult.LEFT_WHILE_SENDING, lift.result)
        assertEquals(4, lift.commandsSent)
        assertEquals(emptyList(), result.problems)
    }

    @Test
    fun cardRemovalNotLiftedIsInconclusive() = runTest {
        val result = run("card-removal", lift = false)
        assertEquals(RunStatus.NOT_LIFTED, result.status)
        assertEquals(Verdict.INCONCLUSIVE, verdict("card-removal", result, "generic_error"))
    }

    @Test
    fun walletActionRequiredNeedsTheCdcvmAnswer() = runTest {
        val good = run("wallet-action-required", FakeTransport(SimulatedEpiWallet(SimulatedEpiWallet.Profile.CDCVM_REQUIRED)))
        assertEquals(RunStatus.COMPLETED, good.status)
        assertEquals(emptyList(), good.problems)
        assertEquals(3, good.events.mapNotNull { it.event as? TraceEvent.PhoneDetected }.size)

        val happy = run("wallet-action-required")
        assertTrue(happy.problems.any { "expected AAC" in it } && happy.problems.any { "wallet status DF4B" in it }, happy.problems.toString())
    }

    @Test
    fun skippingACriticalWaitMakesTheRunInconclusive() = runTest {
        val result = run("wallet-action-required", FakeTransport(SimulatedEpiWallet(SimulatedEpiWallet.Profile.CDCVM_REQUIRED)), skipWaits = true)
        assertTrue(result.problems.count { "was skipped" in it } == 2, result.problems.toString())
    }

    @Test
    fun aRefusingWalletGetsTheReopenAdvice() = runTest {
        val result = run("happy-path", FakeTransport(SimulatedEpiWallet(SimulatedEpiWallet.Profile.REFUSE_ALL)))
        assertTrue(result.problems.any { "refusing commands" in it }, result.problems.toString())
    }

    @Test
    fun noPhoneIsNotRun() = runTest {
        val fake = FakeTransport()
        val runner = ScenarioRunner(fake, scenarios.getValue("happy-path"), timeSource = testScheduler.timeSource)
        val result = runner.run()
        assertEquals(RunStatus.NO_PHONE, result.status)
        assertEquals(Verdict.NOT_RUN, verdict("happy-path", result, "success"))
    }

    @Test
    fun fieldOffWithoutFieldControlIsAFieldError() = runTest {
        val fake = FakeTransport(capabilities = Capability.entries.toSet() - Capability.FIELD_CONTROL)
        val result = run("interrupted-transaction", fake)
        assertEquals(RunStatus.FIELD_ERROR, result.status)
        assertTrue(result.problems.any { "RF field could not be controlled" in it })
    }

    @Test
    fun noPresenceFallsBackToAFieldCycleAndReconnectsOnce() = runTest {
        val fake = FakeTransport(
            SimulatedEpiWallet(SimulatedEpiWallet.Profile.CDCVM_REQUIRED),
            capabilities = Capability.entries.toSet() - Capability.PRESENCE_WITHOUT_APDU,
        ).apply { staleAfterFieldCycle = true }
        val result = run("wallet-action-required", fake)
        assertEquals(RunStatus.COMPLETED, result.status, result.events.joinToString("\n"))
        assertTrue(result.lifts().all { it.result == LiftResult.UNKNOWN })
        assertTrue(result.events.any { (it.event as? TraceEvent.Note)?.text?.contains("reconnected once") == true })
        assertEquals(emptyList(), result.problems)
    }

    @Test
    fun parametersOverrideDefaults() = runTest {
        val result = run("delayed-response", parameters = mapOf("gpo_delay_ms" to JsonPrimitive(1500)))
        val wait = result.events.mapNotNull { it.event as? TraceEvent.Wait }.single()
        assertEquals(1500, wait.plannedMs)
        assertTrue(wait.inTap)
    }

    @Test
    fun assembledRunKeepsTheScenarioSnapshot() = runTest {
        val scenario: Scenario = scenarios.getValue("happy-path")
        val result = run("happy-path")
        val outcomes = RunAssembler.questions(scenario, definitions).map { RunAssembler.answer(it, "success", definitions, "now") }
        val runRecord = RunAssembler.assemble("r1", scenario, result, outcomes, "", "start", "end")
        assertEquals(Verdict.PASS, runRecord.verdict)
        assertEquals("happy-path", runRecord.scenarioSnapshot["id"]!!.let { (it as JsonPrimitive).content })
        assertEquals(definitions.first { it.id == "success" }.label, runRecord.outcomes.single().answerLabel)
    }

    @Test
    fun breakpointBeforeGenerateAcCanChangeTheAmount() = runTest {
        val fake = FakeTransport()
        val paused = mutableListOf<String>()
        val host = object : RunnerHost {
            override suspend fun pause(command: PausedCommand): PauseDecision {
                paused += command.label
                val dol = command.dol ?: return PauseDecision.Send
                val data = DolEdit.replace(dol, DolEdit.data(command.apdu), 0x9F02, "4242".hexToBytes())
                return PauseDecision.SendEdited(DolEdit.rebuild(command.apdu, data))
            }
        }
        val scenario = scenarios.getValue("happy-path")
        val gacIndex = scenario.taps.first().steps.indexOfFirst { it.op == StepOp.GENERATE_AC }
        val runner = ScenarioRunner(fake, scenario, host = host, timeSource = testScheduler.timeSource, mode = RunMode.BREAKPOINTS)
        runner.breakpoints = setOf(ScenarioRunner.stepKey(0, gacIndex, scenario.taps.first().steps[gacIndex]))
        val job = backgroundScope.tester(runner, fake)
        val result = runner.run().also { job.cancel() }

        assertEquals(1, paused.size, paused.toString())
        val gac = result.apdus().last()
        assertTrue(gac.command.contains("000000004242"), gac.command)
        assertTrue(gac.editedFrom != null)
        assertEquals(BreakpointAction.EDIT, result.events.mapNotNull { it.event as? TraceEvent.Breakpoint }.single().action)
        assertTrue(result.modified)
        assertEquals(Verdict.INCONCLUSIVE, verdict("happy-path", result, "success"))
    }

    @Test
    fun stepModePausesBeforeEveryCommandAndContinueRunsOn() = runTest {
        val fake = FakeTransport()
        var pauses = 0
        val host = object : RunnerHost {
            override suspend fun pause(command: PausedCommand): PauseDecision = if (++pauses == 2) PauseDecision.Continue else PauseDecision.Send
        }
        val runner = ScenarioRunner(fake, scenarios.getValue("happy-path"), host = host, timeSource = testScheduler.timeSource, mode = RunMode.STEP)
        val job = backgroundScope.tester(runner, fake)
        val result = runner.run().also { job.cancel() }
        assertEquals(2, pauses)
        assertEquals(RunStatus.COMPLETED, result.status)
        assertTrue(!result.modified)
    }

    @Test
    fun askAfterWaitsForTheAnswerBeforeTheNextTap() = runTest {
        val happy = scenarios.getValue("happy-path")
        val tap = happy.taps.single()
        val scenario = happy.copy(
            flow = listOf(tap.copy(id = "first"), tap.copy(id = "second")),
            outcomes = listOf(
                com.epi.nfctester.scenario.ScenarioOutcome("one", "After tap 1?", "success", askAfter = "first"),
                com.epi.nfctester.scenario.ScenarioOutcome("two", "After tap 2?", "success"),
            ),
        )
        val asked = mutableListOf<Pair<String, List<String>>>()
        val answer = kotlinx.coroutines.CompletableDeferred<Unit>()
        val host = object : RunnerHost {
            override suspend fun askOutcomes(tapId: String, outcomeIds: List<String>) {
                asked += tapId to outcomeIds
                answer.await()
            }
        }
        val fake = FakeTransport()
        val runner = ScenarioRunner(fake, scenario, host = host, timeSource = testScheduler.timeSource)
        backgroundScope.tester(runner, fake)
        val result = backgroundScope.async { runner.run() }
        testScheduler.advanceTimeBy(30_000)
        assertEquals(listOf("first" to listOf("one")), asked)
        assertTrue(runner.status.value is RunnerStatus.Asking)
        answer.complete(Unit)
        assertEquals(RunStatus.COMPLETED, result.await().status)
        assertEquals(1, asked.size)
    }
}
