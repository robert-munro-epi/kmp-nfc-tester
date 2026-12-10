package com.epi.nfctester.desktop

import com.epi.nfctester.ui.ReportStore
import java.io.File

/** Writes reports to the workspace `reports/` folder (02-architecture.md, persistence). */
class FileReportStore(private val dir: File) : ReportStore {
    override val location: String get() = dir.path

    override fun save(baseName: String, sessionJson: String, markdown: String): String {
        dir.mkdirs()
        File(dir, "$baseName.nfcsession.json").writeText(sessionJson)
        val md = File(dir, "$baseName.md")
        md.writeText(markdown)
        return md.path
    }
}

/** The workspace is the repo checkout when the app runs from it, otherwise `~/NfcPaymentTester`. */
object Workspace {
    fun reportsDir(): File = File(root(), "reports")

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
