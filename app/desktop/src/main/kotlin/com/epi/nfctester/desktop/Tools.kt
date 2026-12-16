package com.epi.nfctester.desktop

import com.epi.nfctester.ui.SnapshotException
import java.io.File
import java.util.concurrent.TimeUnit

/** Command line tools the desktop app uses for snapshots: adb. */
internal object Tools {
    private val home = System.getProperty("user.home")

    fun adb(): String? = find(
        "adb",
        listOfNotNull(System.getenv("ANDROID_HOME"), System.getenv("ANDROID_SDK_ROOT"), "$home/Library/Android/sdk", "$home/Android/Sdk")
            .map { "$it/platform-tools" },
    )

    /** Apps started from the Dock do not get the shell PATH, so look in the Homebrew folders too. */
    fun find(name: String, dirs: List<String> = emptyList()): String? =
        (dirs + listOf("/opt/homebrew/bin", "/usr/local/bin") + System.getenv("PATH").orEmpty().split(File.pathSeparator))
            .map { "$it/$name" }
            .firstOrNull { File(it).canExecute() }

    fun run(tool: String, args: List<String>, timeoutSeconds: Long = 15): ByteArray {
        val name = File(tool).name
        val process = try {
            ProcessBuilder(listOf(tool) + args).redirectErrorStream(false).start()
        } catch (e: Exception) {
            throw SnapshotException("Could not start $name: ${e.message}")
        }
        val bytes = process.inputStream.readBytes()
        if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
            process.destroy()
            throw SnapshotException("$name did not answer in $timeoutSeconds s")
        }
        if (process.exitValue() != 0) {
            throw SnapshotException("$name failed: ${process.errorStream.readBytes().decodeToString().trim().ifEmpty { "exit ${process.exitValue()}" }}")
        }
        return bytes
    }

    fun adb(args: List<String>): ByteArray =
        run(adb() ?: throw SnapshotException("adb not found. Install the Android platform tools or set ANDROID_HOME."), args)
}
