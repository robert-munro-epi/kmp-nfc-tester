package com.epi.nfctester.scenario

import com.epi.nfctester.scenario.migration.PythonMigrator
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Migrating each Python scenario must give the committed scenario, ignoring texts (labels, messages,
 * prompts, questions, instructions, notes, summaries) and outcome ids, which were edited by hand
 * (05-scenario-format.md appendix A.2). `python_app/` is local only (not committed), so the test is skipped
 * when it is missing, for example in CI.
 */
class PythonMigrationTest {
    private val pythonDir = File("../../python_app/NfcPaymentTesterApp/scenarios")
    private val committed = BundledScenarios.load().filterIsInstance<LoadResult.Loaded>().associate { it.scenario.id to it.scenario }

    @Test
    fun everyPythonScenarioMigratesToTheCommittedStructure() {
        if (!pythonDir.isDirectory) {
            println("Skipped: ${pythonDir.path} not found")
            return
        }
        val files = pythonDir.listFiles { f -> f.name.endsWith(".json") }!!.sortedBy { it.name }
        assertEquals(9, files.size)
        files.forEach { file ->
            val number = file.name.take(2).toInt()
            val migrated = PythonMigrator.migrate(file.name, file.readText(), confirmed = number <= 7)
            val expected = committed.getValue(migrated.id)
            assertEquals(structure(expected), structure(migrated), file.name)
        }
    }

    private fun structure(s: Scenario) = s.copy(
        summary = "",
        notes = null,
        instructions = emptyList(),
        tags = emptyList(),
        environments = emptyList(),
        parameters = s.parameters.map { it.copy(label = "") },
        outcomes = s.outcomes.map { it.copy(id = "", question = "") },
        flow = s.flow.map { item ->
            when (item) {
                is TapItem -> item.copy(label = null, prompt = null, steps = item.steps.map { it.copy(label = null, message = null) })
                is WaitItem -> item.copy(label = null, message = null)
                is MessageItem -> item.copy(text = "")
            }
        },
    )
}
