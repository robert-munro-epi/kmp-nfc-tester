package com.epi.nfctester.android

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.epi.nfctester.ui.ScenarioStore
import java.io.File

/**
 * Scenarios created or edited on the phone, in app storage (`files/scenarios`). Bundled scenarios stay read only.
 * Import uses the system file picker ([pickDocument]), export the share sheet.
 */
class AndroidScenarioStore(
    private val context: Context,
    private val pickDocument: suspend () -> Uri?,
) : ScenarioStore {
    private val dir = File(context.filesDir, "scenarios")

    override val location: String get() = "App storage"
    override val replacesBundled: Boolean get() = false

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
        val uri = pickDocument() ?: return null
        val resolver = context.contentResolver
        val name = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        } ?: "imported$SUFFIX"
        val text = resolver.openInputStream(uri)?.use { it.readBytes().decodeToString() } ?: return null
        return name to text
    }

    override val exportLabel: String get() = "Share"

    override fun export(fileName: String, text: String) {
        val out = File(context.cacheDir, "export").apply { mkdirs() }.let { File(it, fileName) }
        out.writeText(text)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.reports", out)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, fileName)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, "Share scenario").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private companion object {
        const val SUFFIX = ".scenario.json"
    }
}
