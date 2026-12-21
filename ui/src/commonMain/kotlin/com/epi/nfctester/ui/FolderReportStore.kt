package com.epi.nfctester.ui

/** The file access [FolderReportStore] needs. Paths are relative to the reports folder, with `/` between names. */
interface ReportFiles {
    fun isFile(path: String): Boolean
    fun isDirectory(path: String): Boolean

    /** Names in the folder [path] ("" for the reports folder itself). */
    fun list(path: String): List<String>
    fun modified(path: String): Long
    fun readText(path: String): String = readBytes(path).decodeToString()

    /** Writes a file, making its folders first. */
    fun writeText(path: String, text: String) = writeBytes(path, text.encodeToByteArray())
    fun readBytes(path: String): ByteArray

    /** Writes a file, making its folders first. */
    fun writeBytes(path: String, bytes: ByteArray)

    /** Renames a file or folder; the parent folder of [to] exists. Returns false if it could not. */
    fun move(from: String, to: String): Boolean

    /** Deletes a file, or a folder with everything in it. */
    fun delete(path: String)
}

/**
 * One folder per session (07-trace-and-reports.md section 4): `<name>/<name>.nfcsession.json`, `<name>/<name>.md`
 * and `<name>/snapshots/`. Snapshot paths in the session are relative to its folder, so renaming keeps them valid.
 * Sessions saved before this layout (files side by side, images in `<name>.snapshots/`) move into folders when listed.
 */
open class FolderReportStore(protected val files: ReportFiles, override val location: String) : ReportStore {
    protected fun jsonPath(name: String) = "$name/$name$SUFFIX"
    protected fun mdPath(name: String) = "$name/$name.md"

    override fun save(baseName: String, sessionJson: String, markdown: String): String {
        files.writeText(jsonPath(baseName), sessionJson)
        files.writeText(mdPath(baseName), markdown)
        return mdPath(baseName)
    }

    override fun list(): List<String> {
        moveFlatSessions()
        // Names start with the start date-time, so this is newest first even after a migration or rename touched the files.
        return files.list("").filter { files.isFile(jsonPath(it)) }
            .sortedWith(compareByDescending<String> { it.take(15) }.thenByDescending { files.modified(jsonPath(it)) })
    }

    override fun read(baseName: String): String = files.readText(jsonPath(baseName))

    override fun delete(baseName: String) {
        if (safe(baseName)) files.delete(baseName)
    }

    override fun saveImage(baseName: String, name: String, png: ByteArray): String {
        files.writeBytes("$baseName/$SNAPSHOTS/$name", png)
        return "$SNAPSHOTS/$name"
    }

    override fun readImage(baseName: String, path: String): ByteArray? {
        // Sessions moved from the old layout may still name `<name>.snapshots/...`.
        val relative = if (path.substringBefore('/').endsWith(".snapshots")) "$SNAPSHOTS/${path.substringAfter('/')}" else path
        val full = "$baseName/$relative"
        return full.takeIf { safe(baseName) && relative.split('/').none { it == ".." || it.isEmpty() } && files.isFile(it) }?.let(files::readBytes)
    }

    override fun rename(baseName: String, newBaseName: String): String {
        val wanted = newBaseName.trim()
        if (wanted.isEmpty() || wanted == baseName || !safe(baseName)) return baseName
        val name = generateSequence(1) { it + 1 }.map { if (it == 1) wanted else "$wanted-$it" }
            .first { !files.isDirectory(it) && !files.isFile(it) }
        check(files.move(baseName, name)) { "could not rename the folder $baseName" }
        files.move("$name/$baseName$SUFFIX", jsonPath(name))
        if (files.isFile("$name/$baseName.md")) files.move("$name/$baseName.md", mdPath(name))
        return name
    }

    /** Moves sessions of the old flat layout into their own folders. */
    private fun moveFlatSessions() {
        files.list("").filter { it.endsWith(SUFFIX) && files.isFile(it) }.forEach { file ->
            val name = file.removeSuffix(SUFFIX)
            if (files.isDirectory(name) || files.isFile(name)) return@forEach
            val oldImages = "$name.snapshots/"
            fun moved(text: String) = text.replace(oldImages, "$SNAPSHOTS/")
            files.writeText(jsonPath(name), moved(files.readText(file)))
            if (files.isFile("$name.md")) {
                files.writeText(mdPath(name), moved(files.readText("$name.md")))
                files.delete("$name.md")
            }
            if (files.isDirectory("$name.snapshots")) files.move("$name.snapshots", "$name/$SNAPSHOTS")
            files.delete(file)
        }
    }

    private fun safe(name: String) = name.isNotEmpty() && '/' !in name && '\\' !in name && name != "." && name != ".."

    companion object {
        const val SUFFIX = ".nfcsession.json"
        const val SNAPSHOTS = "snapshots"
    }
}
