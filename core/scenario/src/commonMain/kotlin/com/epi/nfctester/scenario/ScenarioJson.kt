package com.epi.nfctester.scenario

import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonNamingStrategy

/** JSON settings for scenario files. Unknown keys are errors (validation rule 7). */
val ScenarioJson: Json = Json {
    namingStrategy = JsonNamingStrategy.SnakeCase
    ignoreUnknownKeys = false
    explicitNulls = false
    encodeDefaults = false
    prettyPrint = true
    prettyPrintIndent = "  "
}

sealed interface LoadResult {
    val fileName: String

    data class Loaded(override val fileName: String, val scenario: Scenario) : LoadResult

    data class Failed(override val fileName: String, val error: String) : LoadResult
}

object ScenarioLoader {
    fun load(fileName: String, text: String): LoadResult = try {
        LoadResult.Loaded(fileName, ScenarioJson.decodeFromString(Scenario.serializer(), text))
    } catch (e: SerializationException) {
        LoadResult.Failed(fileName, e.message ?: "Invalid scenario")
    } catch (e: IllegalArgumentException) {
        LoadResult.Failed(fileName, e.message ?: "Invalid scenario")
    }

    fun encode(scenario: Scenario): String = ScenarioJson.encodeToString(Scenario.serializer(), scenario) + "\n"

    fun loadOutcomes(text: String): List<OutcomeDefinition> =
        ScenarioJson.decodeFromString(ListSerializer(OutcomeDefinition.serializer()), text)
}

/** Scenarios and outcome catalogue bundled into the app from the repo `scenarios/` folder at build time. */
object BundledScenarios {
    const val OUTCOMES_FILE = "outcomes.json"

    val files: Map<String, String> get() = EmbeddedScenarioFiles.files

    fun outcomes(): List<OutcomeDefinition> = ScenarioLoader.loadOutcomes(files.getValue(OUTCOMES_FILE))

    fun load(): List<LoadResult> = files.filterKeys { it.endsWith(".scenario.json") }.map { (name, text) -> ScenarioLoader.load(name, text) }
}
