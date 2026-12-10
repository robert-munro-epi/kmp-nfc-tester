package com.epi.nfctester.scenario.run

import com.epi.nfctester.scenario.OutcomeDefinition
import com.epi.nfctester.scenario.Scenario
import com.epi.nfctester.scenario.ScenarioJson
import com.epi.nfctester.trace.Run
import com.epi.nfctester.trace.RunMode
import com.epi.nfctester.trace.RunOutcome
import com.epi.nfctester.trace.RunStatus
import com.epi.nfctester.trace.ScenarioRef
import com.epi.nfctester.trace.TraceEvent
import com.epi.nfctester.trace.Verdict
import kotlinx.serialization.json.JsonObject

/** Reasons the reader did not provoke the condition (01-product-spec.md section 7.2). */
object Problems {
    fun of(result: RunResult): List<String> {
        val events = result.events.map { it.event }
        val deviations = events.mapNotNull { e ->
            when (e) {
                is TraceEvent.Apdu -> e.deviation?.let { Triple(e.label, it, e.sw) }
                is TraceEvent.ApduFailed -> e.deviation?.let { Triple(e.label, it, null) }
                else -> null
            }
        }
        val problems = deviations.map { (label, text, _) -> "'$label' $text" }.toMutableList()
        val refusals = deviations.map { it.third }.toSet()
        if (deviations.size >= 2 && refusals.size == 1 && refusals.single().let { it != null && it != 0x9000 }) {
            val sw = refusals.single()!!.toString(16).uppercase().padStart(4, '0')
            problems += "the phone answered every checked command with $sw, so the wallet was refusing commands in this session. " +
                "Close the payment screen, open it again and run this scenario again"
        }
        events.filterIsInstance<TraceEvent.Wait>().filter { it.critical && it.skipped }.forEach {
            problems += "the wait '${it.label}' was skipped, so the timing this scenario needs was not met"
        }
        when (result.status) {
            RunStatus.NO_SECOND_TAP -> problems += "no phone was detected for the next tap"
            RunStatus.NOT_LIFTED -> problems += "the phone was not lifted while the reader was still sending"
            RunStatus.FIELD_ERROR -> problems += "the RF field could not be controlled"
            else -> Unit
        }
        if (result.modified) problems += "the run was modified by hand, so it does not show what the scenario tests"
        return problems
    }
}

object Verdicts {
    /** NOT RUN when no phone was detected for the first tap, the run was cancelled, or a question was not answered. */
    fun of(result: RunResult, outcomes: List<RunOutcome>): Verdict {
        if (result.status == RunStatus.NO_PHONE || result.status == RunStatus.CANCELLED) return Verdict.NOT_RUN
        if (outcomes.isEmpty() || outcomes.any { it.answer == null }) return Verdict.NOT_RUN
        if (result.problems.isNotEmpty()) return Verdict.INCONCLUSIVE
        return if (outcomes.all { it.answer == it.expected }) Verdict.PASS else Verdict.FAIL
    }
}

/** Builds the trace [Run] from the reader result and the tester's answers. */
object RunAssembler {
    fun questions(scenario: Scenario, definitions: List<OutcomeDefinition>): List<RunOutcome> = scenario.outcomes.map { o ->
        RunOutcome(o.id, o.question, o.expected, definitions.label(o.expected))
    }

    fun answer(outcome: RunOutcome, answer: String?, definitions: List<OutcomeDefinition>, at: String): RunOutcome =
        outcome.copy(answer = answer, answerLabel = answer?.let { definitions.label(it) }, askedAt = at)

    fun assemble(
        id: String,
        scenario: Scenario,
        result: RunResult,
        outcomes: List<RunOutcome>,
        testerNote: String,
        startedAt: String,
        finishedAt: String,
        mode: RunMode = RunMode.AUTO,
    ): Run = Run(
        id = id,
        scenario = ScenarioRef(scenario.id, scenario.number, scenario.title),
        scenarioSnapshot = ScenarioJson.encodeToJsonElement(Scenario.serializer(), scenario) as JsonObject,
        parameters = result.parameters,
        mode = mode,
        startedAt = startedAt,
        finishedAt = finishedAt,
        status = result.status,
        events = result.events,
        problems = result.problems,
        warnings = result.warnings,
        outcomes = outcomes,
        testerNote = testerNote,
        verdict = Verdicts.of(result, outcomes),
        modified = result.modified,
    )

    private fun List<OutcomeDefinition>.label(id: String) = firstOrNull { it.id == id }?.label ?: id
}
