package com.epi.nfctester.desktop

import com.epi.nfctester.ui.FolderReportStore
import com.epi.nfctester.ui.JavaReportFiles
import java.io.File

/** Writes reports to the workspace `reports/` folder, one folder per session (02-architecture.md, persistence). */
class FileReportStore(private val dir: File) : FolderReportStore(JavaReportFiles(dir), dir.path) {
    override val canImport: Boolean get() = true

    override suspend fun pickImport(): Pair<String, String>? {
        val dialog = java.awt.FileDialog(null as java.awt.Frame?, "Import report", java.awt.FileDialog.LOAD)
        dialog.setFilenameFilter { _, name -> name.endsWith(".md") || name.endsWith(".json") }
        dialog.isVisible = true
        val name = dialog.file ?: return null
        val file = File(dialog.directory, name)
        return file.name to file.readText()
    }

    override val canReveal: Boolean get() = System.getProperty("os.name").startsWith("Mac")

    override fun reveal(baseName: String) {
        ProcessBuilder("open", "-R", File(dir, jsonPath(baseName)).path).start()
    }
}

/** The workspace is the repo checkout when the app runs from it, otherwise `~/NfcPaymentTester`. */
object Workspace {
    fun reportsDir(): File = File(root(), "reports")

    fun scenariosDir(): File = File(root(), "scenarios")

    private fun root(): File {
        System.getProperty("nfctester.workspace")?.let { return File(it) }
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        while (dir != null) {
            if (File(dir, "scenarios/outcomes.json").isFile && File(dir, "settings.gradle.kts").isFile) return dir
            dir = dir.parentFile
        }
        return File(System.getProperty("user.home"), "NfcPaymentTester")
    }
}
