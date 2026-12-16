package com.epi.nfctester.desktop

import com.epi.nfctester.ui.ScenarioStore
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

/** Scenario files in the workspace `scenarios/` folder, edited in place (06-ui-ux.md section 2.8). */
class FileScenarioStore(private val dir: File) : ScenarioStore {
    override val location: String get() = dir.path

    /** The repo checkout: its `scenarios/` folder is the source of the bundled files. */
    override val replacesBundled: Boolean get() = File(dir, "outcomes.json").isFile

    override fun list(): Map<String, String> =
        dir.listFiles { f -> f.name.endsWith(SUFFIX) }.orEmpty().associate { it.name to it.readText() }

    override fun save(fileName: String, text: String) {
        dir.mkdirs()
        File(dir, fileName).writeText(text)
    }

    override fun delete(fileName: String) {
        File(dir, fileName).delete()
    }

    override suspend fun pickImport(): Pair<String, String>? {
        val dialog = FileDialog(null as Frame?, "Import scenario", FileDialog.LOAD)
        dialog.setFilenameFilter { _, name -> name.endsWith(".json") }
        dialog.isVisible = true
        val name = dialog.file ?: return null
        val file = File(dialog.directory, name)
        return file.name to file.readText()
    }

    override val exportLabel: String get() = "Export"

    override fun export(fileName: String, text: String) {
        val dialog = FileDialog(null as Frame?, "Export scenario", FileDialog.SAVE)
        dialog.file = fileName
        dialog.isVisible = true
        val name = dialog.file ?: return
        File(dialog.directory, name).writeText(text)
    }

    private companion object {
        const val SUFFIX = ".scenario.json"
    }
}
