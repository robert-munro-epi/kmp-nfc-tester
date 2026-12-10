package com.epi.nfctester.scenario

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class ValidatorTest {
    private val outcomes = BundledScenarios.outcomes()

    private fun scenario(flow: String, extra: String = "", outcomes: String = """[{"id": "r", "question": "Q", "expected": "success"}]""") = """
        {"format": "nfc-tester-scenario/1", "id": "t", "number": 99, "title": "T", "summary": "S", $extra
         "outcomes": $outcomes, "flow": $flow}
    """.trimIndent()

    private fun issues(json: String): List<ValidationIssue> {
        val loaded = assertIs<LoadResult.Loaded>(ScenarioLoader.load("t.scenario.json", json))
        return ScenarioValidator.validate(loaded.scenario, outcomes)
    }

    private fun rules(json: String, severity: Severity = Severity.ERROR) = issues(json).filter { it.severity == severity }.map { it.rule }

    private fun tap(vararg steps: String, end: String = "lift") = """[{"type": "tap", "end": "$end", "steps": [${steps.joinToString()}]}]"""

    @Test
    fun unknownKeysAreRejectedByTheLoader() {
        val result = ScenarioLoader.load("t", scenario(tap("""{"op": "select_ppse", "expct": {"sw": "9000"}}""")))
        assertIs<LoadResult.Failed>(result)
        assertTrue("expct" in result.error)
    }

    @Test
    fun keysThatDoNotFitTheOpAreErrors() {
        assertEquals(listOf(7), rules(scenario(tap("""{"op": "select_ppse", "hex": "00A4040000"}"""))))
    }

    @Test
    fun outcomesMustBeExpectableAndAskAfterMustExist() {
        val json = scenario(tap("""{"op": "select_ppse"}"""), outcomes = """[{"id": "a", "question": "Q", "expected": "nothing"},
            {"id": "b", "question": "Q", "expected": "success", "ask_after": "tap9"}]""")
        assertEquals(listOf(2, 2), rules(json))
    }

    @Test
    fun parameterReferencesMustExistAndFit() {
        val params = """"parameters": [{"id": "amount", "label": "A", "type": "amount_minor", "default": 100}],"""
        val json = scenario(tap("""{"op": "select_ppse", "delay_before_ms": "${'$'}{amount}"}""", """{"op": "gpo", "delay_before_ms": "${'$'}{nope}"}"""), params)
        assertEquals(listOf(3, 3), rules(json))
    }

    @Test
    fun apduHexIsChecked() {
        val json = scenario(tap(
            """{"op": "apdu", "hex": "00A4"}""",
            """{"op": "apdu", "hex": "00A404000700"}""",
            """{"op": "apdu", "hex": "00A4040002A0B1"}""",
            """{"op": "apdu", "hex": "00A4040002A0B100"}""",
            """{"op": "apdu", "hex": "00B2011400"}""",
        ))
        assertEquals(listOf(4, 4), rules(json))
    }

    @Test
    fun sendUntilLiftAndFieldOffMustEndTheTap() {
        assertEquals(listOf(5), rules(scenario(tap("""{"op": "send_until_lift", "hex": "00A4040000"}"""))))
        assertEquals(emptyList(), rules(scenario(tap("""{"op": "send_until_lift", "hex": "00A4040000"}""", end = "none"))))
        assertEquals(listOf(6), rules(scenario(tap("""{"op": "field_off"}""", """{"op": "select_ppse"}""", end = "none"))))
        assertEquals(emptyList(), rules(scenario(tap("""{"op": "field_off", "on_after_ms": 1500}""", """{"op": "select_ppse"}"""))))
    }

    @Test
    fun warningsForTimingAndDeadSessions() {
        val json = scenario(tap(
            """{"op": "gpo", "delay_before_ms": 3000}""",
            """{"op": "read_records", "expect": {"sw": "6985"}}""",
            """{"op": "generate_ac"}""",
            """{"op": "generate_ac"}""",
        ))
        assertEquals(emptyList(), rules(json))
        assertEquals(listOf(1, 2, 3, 3, 4), rules(json, Severity.WARNING).sorted())
    }

    @Test
    fun uncriticalLongWaitBetweenTapsWarns() {
        val flow = """[{"type": "tap", "id": "a", "steps": [{"op": "select_ppse"}]}, {"type": "wait", "duration_ms": 40000},
            {"type": "tap", "id": "b", "steps": [{"op": "select_ppse"}]}]"""
        assertEquals(listOf(2), rules(scenario(flow), Severity.WARNING))
    }

    @Test
    fun duplicateIdAndNumber() {
        val a = (ScenarioLoader.load("a", scenario(tap("""{"op": "select_ppse"}"""))) as LoadResult.Loaded).scenario
        val b = a.copy()
        assertEquals(listOf(1, 1), ScenarioValidator.validate(a, outcomes, listOf(a, b)).map { it.rule })
        assertEquals(emptyList(), ScenarioValidator.validate(a, outcomes, listOf(a, b.copy(id = "other", status = ScenarioStatus.DISABLED))))
    }
}
