package com.epi.nfctester.android

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.epi.nfctester.ui.ReportStore
import java.io.File

/** Reports in app storage (`files/reports`), exported with the share sheet (02-architecture.md, persistence). */
class AndroidReportStore(
    private val context: Context,
    private val pickDocument: suspend () -> android.net.Uri?,
) : ReportStore {
    private val dir = File(context.filesDir, "reports")

    override val location: String get() = "App storage (share to export)"

    override val canImport: Boolean get() = true

    override suspend fun pickImport(): Pair<String, String>? {
        val uri = pickDocument() ?: return null
        val resolver = context.contentResolver
        val name = resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: "imported.md"
        val text = resolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } ?: return null
        return name to text
    }

    override fun save(baseName: String, sessionJson: String, markdown: String): String {
        dir.mkdirs()
        File(dir, baseName + SUFFIX).writeText(sessionJson)
        val md = File(dir, "$baseName.md")
        md.writeText(markdown)
        return md.name
    }

    override fun list(): List<String> =
        dir.listFiles { f -> f.name.endsWith(SUFFIX) }.orEmpty()
            .sortedByDescending { it.lastModified() }
            .map { it.name.removeSuffix(SUFFIX) }

    override fun read(baseName: String): String = File(dir, baseName + SUFFIX).readText()

    override fun delete(baseName: String) {
        File(dir, baseName + SUFFIX).delete()
        File(dir, "$baseName.md").delete()
        File(dir, "$baseName.snapshots").deleteRecursively()
    }

    override fun saveImage(baseName: String, name: String, png: ByteArray): String {
        val folder = File(dir, "$baseName.snapshots").apply { mkdirs() }
        File(folder, name).writeBytes(png)
        return "$baseName.snapshots/$name"
    }

    override fun readImage(baseName: String, path: String): ByteArray? =
        File(dir, path).takeIf { it.isFile && it.canonicalPath.startsWith(dir.canonicalPath) }?.readBytes()

    override val canReveal: Boolean get() = true
    override val revealLabel: String get() = "Share"

    /** Shares the Markdown report and the session JSON. */
    override fun reveal(baseName: String) {
        val images = File(dir, "$baseName.snapshots").listFiles().orEmpty().sortedBy { it.name }
        val uris = (listOf("$baseName.md", baseName + SUFFIX).map { File(dir, it) } + images)
            .filter { it.isFile }
            .map { FileProvider.getUriForFile(context, "${context.packageName}.reports", it) }
        if (uris.isEmpty()) return
        val send = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = if (images.isEmpty()) "text/*" else "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            putExtra(Intent.EXTRA_SUBJECT, "NFC test report $baseName")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Share report").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private companion object {
        const val SUFFIX = ".nfcsession.json"
    }
}
