package com.epi.nfctester.ui

import com.epi.nfctester.scenario.BundledScenarios
import com.epi.nfctester.scenario.LoadResult
import com.epi.nfctester.scenario.RequiredCapability
import com.epi.nfctester.scenario.Scenario
import com.epi.nfctester.scenario.ScenarioStatus
import com.epi.nfctester.scenario.ScenarioValidator
import com.epi.nfctester.scenario.ValidationIssue
import com.epi.nfctester.scenario.requiredCapabilities

/** A row of the scenario list: either a scenario with its findings, or a file that failed to load. */
sealed interface CatalogEntry {
    val fileName: String

    data class Valid(
        override val fileName: String,
        val scenario: Scenario,
        val issues: List<ValidationIssue>,
        val capabilities: List<RequiredCapability>,
    ) : CatalogEntry

    data class Broken(override val fileName: String, val error: String) : CatalogEntry
}

object ScenarioCatalog {
    fun bundled(platform: PlatformInfo): List<CatalogEntry> {
        val outcomes = BundledScenarios.outcomes()
        val results = BundledScenarios.load()
        val scenarios = results.filterIsInstance<LoadResult.Loaded>().map { it.scenario }
        return results.map { result ->
            when (result) {
                is LoadResult.Failed -> CatalogEntry.Broken(result.fileName, result.error)
                is LoadResult.Loaded -> CatalogEntry.Valid(
                    result.fileName,
                    result.scenario,
                    ScenarioValidator.validate(result.scenario, outcomes, scenarios, platform.capabilities),
                    result.scenario.requiredCapabilities(),
                )
            }
        }.filterNot { it is CatalogEntry.Valid && it.scenario.status == ScenarioStatus.DISABLED }
            .sortedWith(compareBy({ it !is CatalogEntry.Valid }, { (it as? CatalogEntry.Valid)?.scenario?.number ?: 0 }, { it.fileName }))
    }
}

/** Capabilities the scenario needs that [transport] lacks (03-transport.md section 2). */
internal fun CatalogEntry.Valid.missingCapabilities(transport: com.epi.nfctester.transport.NfcTransport?) =
    if (transport == null) emptyList() else capabilities.filter { it.capability !in transport.capabilities }
