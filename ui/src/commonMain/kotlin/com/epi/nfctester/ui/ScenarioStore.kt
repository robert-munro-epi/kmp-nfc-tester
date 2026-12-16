package com.epi.nfctester.ui

/** Scenario files the tester can create and change (01-product-spec.md F8, 06-ui-ux.md section 2.8). */
interface ScenarioStore {
    /** Where the files are, for the UI. */
    val location: String

    /**
     * True when the folder is the repo `scenarios/` folder (desktop run from the checkout): its files replace the
     * bundled ones. Otherwise bundled scenarios stay, read only, and stored files are added (same name wins).
     */
    val replacesBundled: Boolean

    /** `*.scenario.json` file name to text. */
    fun list(): Map<String, String>

    fun save(fileName: String, text: String)

    fun delete(fileName: String)

    /** Lets the tester pick a scenario file. Null when cancelled. Returns file name and text. */
    suspend fun pickImport(): Pair<String, String>?

    val exportLabel: String

    /** Saves a copy elsewhere (desktop) or shares it (Android). */
    fun export(fileName: String, text: String)
}

/** Keeps files in memory: tests and platforms without storage. */
class MemoryScenarioStore(override val replacesBundled: Boolean = false) : ScenarioStore {
    val files = mutableMapOf<String, String>()
    override val location = "memory"
    override fun list(): Map<String, String> = files.toMap()
    override fun save(fileName: String, text: String) {
        files[fileName] = text
    }
    override fun delete(fileName: String) {
        files -= fileName
    }
    override suspend fun pickImport(): Pair<String, String>? = null
    override val exportLabel = "Export"
    override fun export(fileName: String, text: String) {}
}
