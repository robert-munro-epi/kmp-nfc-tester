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

    override fun list(): List<String> =
        dir.listFiles { f -> f.name.endsWith(SUFFIX) }.orEmpty()
            .sortedByDescending { it.lastModified() }
            .map { it.name.removeSuffix(SUFFIX) }

    override fun read(baseName: String): String = File(dir, baseName + SUFFIX).readText()

    override fun delete(baseName: String) {
        File(dir, baseName + SUFFIX).delete()
        File(dir, "$baseName.md").delete()
    }

    override val canReveal: Boolean get() = System.getProperty("os.name").startsWith("Mac")

    override fun reveal(baseName: String) {
        ProcessBuilder("open", "-R", File(dir, baseName + SUFFIX).path).start()
    }

    private companion object {
        const val SUFFIX = ".nfcsession.json"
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
