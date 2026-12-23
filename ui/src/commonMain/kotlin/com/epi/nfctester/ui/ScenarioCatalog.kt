package com.epi.nfctester.ui

import com.epi.nfctester.scenario.BundledScenarios
import com.epi.nfctester.scenario.LoadResult
import com.epi.nfctester.scenario.RequiredCapability
import com.epi.nfctester.scenario.Scenario
import com.epi.nfctester.scenario.ScenarioLoader
import com.epi.nfctester.scenario.ScenarioStatus
import com.epi.nfctester.scenario.ScenarioValidator
import com.epi.nfctester.scenario.ValidationIssue
import com.epi.nfctester.scenario.requiredCapabilities

/** A row of the scenario list: either a scenario with its findings, or a file that failed to load. */
sealed interface CatalogEntry {
    val fileName: String

    /** In the [ScenarioStore], so it can be edited and deleted. Bundled files are read only. */
    val editable: Boolean

    data class Valid(
        override val fileName: String,
        val scenario: Scenario,
        val issues: List<ValidationIssue>,
        val capabilities: List<RequiredCapability>,
        override val editable: Boolean = false,
    ) : CatalogEntry

    data class Broken(override val fileName: String, val error: String, override val editable: Boolean = false) : CatalogEntry
}

object ScenarioCatalog {
    fun bundled(platform: PlatformInfo): List<CatalogEntry> = load(platform, null)

    /** Bundled scenarios plus the store's files (06-ui-ux.md section 2.8). Disabled scenarios show only if editable. */
    fun load(platform: PlatformInfo, store: ScenarioStore?): List<CatalogEntry> {
        val outcomes = BundledScenarios.outcomes()
        val bundled = if (store?.replacesBundled == true) emptyMap() else BundledScenarios.files.filterKeys { it.endsWith(SUFFIX) }
        val stored = runCatching { store?.list().orEmpty() }.getOrDefault(emptyMap()).filterKeys { it.endsWith(SUFFIX) }
        val files = bundled.mapValues { it.value to false } + stored.mapValues { it.value to true }
        val results = files.map { (name, v) -> ScenarioLoader.load(name, v.first) to v.second }
        val scenarios = results.mapNotNull { (it.first as? LoadResult.Loaded)?.scenario }
        return results.map { (result, editable) ->
            when (result) {
                is LoadResult.Failed -> CatalogEntry.Broken(result.fileName, result.error, editable)
                is LoadResult.Loaded -> CatalogEntry.Valid(
                    result.fileName,
                    result.scenario,
                    ScenarioValidator.validate(result.scenario, outcomes, scenarios, platform.capabilities),
                    result.scenario.requiredCapabilities(),
                    editable,
                )
            }
        }.filterNot { it is CatalogEntry.Valid && it.scenario.status == ScenarioStatus.DISABLED && !it.editable }
            .sortedWith(compareBy({ it !is CatalogEntry.Valid }, { (it as? CatalogEntry.Valid)?.scenario?.number ?: 0 }, { it.fileName }))
    }

    fun fileName(id: String) = "$id$SUFFIX"

    const val SUFFIX = ".scenario.json"
}

/** File name of the built sequence's entry in Scenarios (not a file: sequences live in the session). */
internal const val SEQUENCE_ENTRY = "(sequence)"

/** Capabilities the scenario needs that [transport] lacks (03-transport.md section 2). */
internal fun CatalogEntry.Valid.missingCapabilities(transport: com.epi.nfctester.transport.NfcTransport?) =
    if (transport == null) emptyList() else capabilities.filter { it.capability !in transport.capabilities }
