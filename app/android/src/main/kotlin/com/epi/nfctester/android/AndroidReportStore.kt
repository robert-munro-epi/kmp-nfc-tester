package com.epi.nfctester.android

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.epi.nfctester.ui.FolderReportStore
import com.epi.nfctester.ui.JavaReportFiles
import java.io.File

/** Reports in app storage (`files/reports`, one folder per session), exported with the share sheet (02-architecture.md, persistence). */
class AndroidReportStore(
    private val context: Context,
    private val pickDocument: suspend () -> android.net.Uri?,
    private val dir: File = File(context.filesDir, "reports"),
) : FolderReportStore(JavaReportFiles(dir), "App storage (share to export)") {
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

    override val canReveal: Boolean get() = true
    override val revealLabel: String get() = "Share"

    /** Shares the Markdown report, the session JSON and the snapshot images. */
    override fun reveal(baseName: String) {
        val images = File(dir, "$baseName/$SNAPSHOTS").listFiles().orEmpty().sortedBy { it.name }
        val uris = (listOf(mdPath(baseName), jsonPath(baseName)).map { File(dir, it) } + images)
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
}
