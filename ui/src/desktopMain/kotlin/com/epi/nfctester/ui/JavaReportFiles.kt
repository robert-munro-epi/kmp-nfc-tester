package com.epi.nfctester.ui

import java.io.File

/** [ReportFiles] on a folder of this computer. */
class JavaReportFiles(val root: File) : ReportFiles {
    private fun f(path: String) = if (path.isEmpty()) root else File(root, path)

    override fun isFile(path: String) = f(path).isFile
    override fun isDirectory(path: String) = f(path).isDirectory
    override fun list(path: String): List<String> = f(path).list()?.toList().orEmpty()
    override fun modified(path: String) = f(path).lastModified()
    override fun readBytes(path: String) = f(path).readBytes()

    override fun writeBytes(path: String, bytes: ByteArray) {
        f(path).apply { parentFile?.mkdirs() }.writeBytes(bytes)
    }

    override fun move(from: String, to: String) = f(from).renameTo(f(to))

    override fun delete(path: String) {
        f(path).deleteRecursively()
    }
}
