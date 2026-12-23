package com.epi.nfctester.scenario

import com.epi.nfctester.transport.Capability
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.test.fail

class BundledScenariosTest {
    private val outcomes = BundledScenarios.outcomes()
    private val scenarios = BundledScenarios.load().map {
        when (it) {
            is LoadResult.Loaded -> it.scenario
            is LoadResult.Failed -> fail("${it.fileName}: ${it.error}")
        }
    }

    @Test
    fun allLoadAndValidateWithoutFindings() {
        assertEquals((0..11).toList(), scenarios.map { it.number }.sorted())
        scenarios.forEach { s ->
            // The Android timeout scenario keeps the phone silent on purpose; the iOS silence warning is expected.
            val expected = if (s.id == "transaction-timeout") listOf(1) else emptyList()
            assertEquals(expected, ScenarioValidator.validate(s, outcomes, scenarios).map { it.rule }, s.id)
        }
    }

    @Test
    fun fileNameMatchesId() {
        BundledScenarios.load().filterIsInstance<LoadResult.Loaded>().forEach {
            assertEquals("${it.scenario.id}.scenario.json", it.fileName)
        }
    }

    @Test
    fun encodingRoundTrips() {
        scenarios.forEach { s ->
            val again = ScenarioLoader.load("x", ScenarioLoader.encode(s))
            assertEquals(LoadResult.Loaded("x", s), again)
        }
    }

    @Test
    fun interruptedTransactionNeedsFieldControl() {
        val byId = scenarios.associateBy { it.id }
        val needs = byId.getValue("interrupted-transaction").requiredCapabilities()
        assertTrue(needs.any { it.capability == Capability.FIELD_CONTROL && !it.optional })
        assertEquals(emptyList(), byId.getValue("timeout").requiredCapabilities())
        val android = setOf(Capability.TRANSMIT)
        val warnings = ScenarioValidator.validate(byId.getValue("interrupted-transaction"), outcomes, platformCapabilities = android)
        assertEquals(listOf(5, 5), warnings.map { it.rule })
        assertTrue(warnings.any { "FIELD_CONTROL" in it.message && "optional" !in it.message })
    }

    @Test
    fun encodingRoundTripsEveryScenario() {
        scenarios.forEach { s ->
            val again = ScenarioLoader.load("x", ScenarioLoader.encode(s))
            assertEquals(s, (again as? LoadResult.Loaded)?.scenario, s.id)
        }
    }
}
