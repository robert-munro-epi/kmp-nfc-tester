package com.epi.nfctester.scenario

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

class SequenceTest {
    private val outcomes = BundledScenarios.outcomes()
    private val scenarios = BundledScenarios.load().map { (it as? LoadResult.Loaded)?.scenario ?: fail(it.toString()) }
    private fun n(number: Int) = scenarios.single { it.number == number }

    @Test
    fun anErrorThenTheHappyPathTwiceIsOneValidScenario() {
        val parts = listOf(n(11), n(0), n(0))
        val s = ScenarioSequence.compose(parts, gapMs = 200, askBetween = true)
        assertEquals(emptyList(), ScenarioValidator.validate(s, outcomes, scenarios).filter { it.severity == Severity.ERROR })
        assertEquals("sequence-11-00-00", s.id)
        assertEquals(parts.sumOf { it.taps.size }, s.taps.size)
        val gaps = s.flow.filterIsInstance<WaitItem>().filter { it.label?.startsWith("Gap") == true }
        assertEquals(listOf(IntOrParam.Value(200), IntOrParam.Value(200)), gaps.map { it.durationMs })
        assertEquals(listOf("s1-tap1", "s2-tap1", null), s.outcomes.map { it.askAfter })
        assertTrue(s.outcomes.first().question.startsWith("11 "), s.outcomes.first().question)
    }

    @Test
    fun withoutAskingBetweenAllQuestionsComeAtTheEndAndParametersStayApart() {
        val withParams = scenarios.first { it.parameters.isNotEmpty() }
        val s = ScenarioSequence.compose(listOf(withParams, withParams), gapMs = 0, askBetween = false)
        assertEquals(emptyList(), ScenarioValidator.validate(s, outcomes, scenarios).filter { it.severity == Severity.ERROR })
        assertTrue(s.outcomes.all { it.askAfter == null })
        assertEquals(withParams.parameters.size * 2, s.parameters.map { it.id }.distinct().size)
        assertTrue(s.flow.none { it is WaitItem && it.label?.startsWith("Gap") == true })
    }

    @Test
    fun withoutALiftBetweenTheQuestionsWaitForTheEnd() {
        val parts = listOf(n(11), n(0))
        val off = ScenarioSequence.compose(parts, gapMs = 300, askBetween = true, join = SequenceJoin.FIELD_OFF)
        assertEquals(emptyList(), ScenarioValidator.validate(off, outcomes, scenarios).filter { it.severity == Severity.ERROR })
        assertTrue(off.outcomes.all { it.askAfter == null })
        val first = off.taps.first()
        assertEquals(TapEnd.NONE, first.end)
        assertEquals(StepOp.FIELD_OFF to IntOrParam.Value(300), first.steps.last().op to first.steps.last().onAfterMs)
        assertEquals(TapEnd.LIFT, off.taps.last().end)

        val same = ScenarioSequence.compose(parts, gapMs = 200, askBetween = true, join = SequenceJoin.SAME_FIELD, skipLifts = true)
        assertEquals(emptyList(), ScenarioValidator.validate(same, outcomes, scenarios).filter { it.severity == Severity.ERROR })
        assertTrue(same.taps.all { it.end == TapEnd.NONE && it.steps.none { s -> s.op == StepOp.FIELD_OFF } })
    }

    @Test
    fun skippingLiftsKeepsTheLiftBetweenScenarios() {
        val parts = listOf(n(11), n(0))
        val s = ScenarioSequence.compose(parts, gapMs = 200, askBetween = false, join = SequenceJoin.LIFT, skipLifts = true)
        val between = s.taps.filter { it.id?.startsWith("s1-") == true }.last()
        assertEquals(TapEnd.LIFT, between.end)
        assertTrue(s.taps.filter { it !== between }.all { it.end == TapEnd.NONE })
    }
}
