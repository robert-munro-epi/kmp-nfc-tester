package com.epi.nfctester.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FolderReportStoreTest {
    /** Files by path; folders exist through the paths below them. */
    private class MemoryFiles : ReportFiles {
        val files = mutableMapOf<String, ByteArray>()
        private var clock = 0L
        val times = mutableMapOf<String, Long>()

        private fun under(path: String) = files.keys.filter { it.startsWith("$path/") }
        override fun isFile(path: String) = path in files
        override fun isDirectory(path: String) = path.isEmpty() || under(path).isNotEmpty()
        override fun list(path: String) =
            files.keys.filter { path.isEmpty() || it.startsWith("$path/") }
                .map { (if (path.isEmpty()) it else it.removePrefix("$path/")).substringBefore('/') }.distinct()
        override fun modified(path: String) = times[path] ?: 0
        override fun readBytes(path: String) = files.getValue(path)
        override fun writeBytes(path: String, bytes: ByteArray) {
            files[path] = bytes
            times[path] = ++clock
        }
        override fun move(from: String, to: String): Boolean {
            if (isFile(from)) files[to] = files.remove(from)!!
            else under(from).forEach { files[to + it.removePrefix(from)] = files.remove(it)!! }
            return true
        }
        override fun delete(path: String) {
            files.remove(path)
            under(path).forEach { files.remove(it) }
        }
    }

    @Test
    fun newestSessionIsFirstEvenWhenOlderFilesWereRewrittenLater() {
        val fs = MemoryFiles()
        val store = FolderReportStore(fs, "reports")
        store.save("20261217-160239-session", "{}", "")
        fs.writeText("20261217-131029-session.nfcsession.json", "{}")
        store.save("20261217-111906-session Round 1", "{}", "")
        assertEquals(
            listOf("20261217-160239-session", "20261217-131029-session", "20261217-111906-session Round 1"),
            store.list(),
        )
    }

    @Test
    fun flatSessionsMoveIntoFoldersAndRenameKeepsTheirImages() {
        val fs = MemoryFiles()
        val old = "20261217-151235-rob"
        fs.writeText("$old.nfcsession.json", """{"image": "$old.snapshots/r1-snapshot-1-phone.jpg"}""")
        fs.writeText("$old.md", "![phone]($old.snapshots/r1-snapshot-1-phone.jpg)")
        fs.writeBytes("$old.snapshots/r1-snapshot-1-phone.jpg", byteArrayOf(1))
        val store = FolderReportStore(fs, "memory")

        assertEquals(listOf(old), store.list())
        assertEquals("""{"image": "snapshots/r1-snapshot-1-phone.jpg"}""", store.read(old))
        assertEquals(setOf("$old/$old.nfcsession.json", "$old/$old.md", "$old/snapshots/r1-snapshot-1-phone.jpg"), fs.files.keys)

        val renamed = store.rename(old, "20261217-151235 Round 1 iPhone")
        assertEquals("20261217-151235 Round 1 iPhone", renamed)
        assertEquals(listOf(renamed), store.list())
        assertEquals(1, store.readImage(renamed, "snapshots/r1-snapshot-1-phone.jpg")?.single())
        assertEquals(1, store.readImage(renamed, "$old.snapshots/r1-snapshot-1-phone.jpg")?.single())
        assertEquals(null, store.readImage(renamed, "../x"))

        store.save("other", "{}", "")
        assertEquals("$renamed-2", store.rename("other", renamed))
        store.delete(renamed)
        assertTrue(fs.files.keys.none { it.startsWith("$renamed/") })
    }
}
