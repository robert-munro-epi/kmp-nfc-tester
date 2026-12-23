package com.epi.nfctester.desktop

import com.epi.nfctester.trace.WalletLog
import com.epi.nfctester.ui.ConnectedPhone
import com.epi.nfctester.ui.PhoneLogRecording
import com.epi.nfctester.ui.PhoneLogs
import com.epi.nfctester.ui.RawLogLine
import com.epi.nfctester.ui.SnapshotException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * The wallet app's lines of the phone under test's log during a run (06-ui-ux.md section 2.16): Android with
 * `adb logcat --uid` and iPhone with `idevicesyslog` from
 * libimobiledevice (kept by process name), both streamed from the run start until the run is saved.
 */
class DesktopPhoneLogs : PhoneLogs {
    override suspend fun start(phone: ConnectedPhone, sinceMillis: Long, appId: String): PhoneLogRecording = withContext(Dispatchers.IO) {
        when {
            phone.id.startsWith("adb:") -> phone.id.removePrefix("adb:").let { serial ->
                AndroidLog(serial, sinceMillis, clockOffset(serial), uids(serial, appId))
            }
            phone.id.startsWith("ios:") -> IosLog.start(phone.id.removePrefix("ios:"))
            else -> throw SnapshotException("no log for ${phone.text}")
        }
    }

    /** Linux user ids of the installed apps whose id starts with [appId]: logcat keeps them across app restarts. */
    private fun uids(serial: String, appId: String): List<String> {
        val out = Tools.adb(listOf("-s", serial, "shell", "pm", "list", "packages", "-U", appId)).decodeToString()
        val uids = out.lines().mapNotNull { line ->
            val pkg = line.substringAfter("package:", "").substringBefore(' ')
            line.substringAfter("uid:", "").trim().takeIf { pkg.startsWith(appId) && it.isNotEmpty() }
        }.distinct()
        if (uids.isEmpty()) throw SnapshotException("no app $appId on the phone. Check the wallet app id in the snapshot settings.")
        return uids
    }

    /** Phone clock minus ours in ms, measured around one `date` call; 0 if the phone does not answer. */
    private fun clockOffset(serial: String): Long {
        val before = System.currentTimeMillis()
        val out = runCatching { Tools.adb(listOf("-s", serial, "shell", "date", "+%s.%N")).decodeToString().trim() }.getOrNull()
        val after = System.currentTimeMillis()
        val phone = out?.let(::epochMillis) ?: return 0
        return phone - (before + after) / 2
    }

    /**
     * `adb logcat --uid` streams from the run start until the run is saved: the wallet writes about 1000 lines a second,
     * so reading the phone's ring buffer only at the end could lose the start of the run.
     */
    private class AndroidLog(serial: String, sinceMillis: Long, val offset: Long, uids: List<String>) : PhoneLogRecording {
        override val source = "adb logcat"
        private val lines = mutableListOf<RawLogLine>()
        private val process: Process = run {
            val adb = Tools.adb() ?: throw SnapshotException("adb not found. Install the Android platform tools or set ANDROID_HOME.")
            val since = sinceMillis + offset - 1_000
            val args = listOf(
                adb, "-s", serial, "logcat", "-v", "epoch", "--uid=${uids.joinToString(",")}",
                "-T", "${since / 1000}.${(since % 1000).toString().padStart(3, '0')}",
            )
            try {
                ProcessBuilder(args).redirectError(ProcessBuilder.Redirect.DISCARD).start()
            } catch (e: Exception) {
                throw SnapshotException("Could not start adb logcat: ${e.message}")
            }
        }
        private val reader = thread(isDaemon = true, name = "adb logcat") {
            process.inputStream.bufferedReader().useLines { all ->
                all.forEach { line ->
                    val m = LOGCAT.find(line) ?: return@forEach
                    val (time, level, tag, text) = m.destructured
                    val at = epochMillis(time) ?: return@forEach
                    synchronized(lines) { lines += RawLogLine(at - offset, level, tag.trim(), text) }
                }
            }
        }

        override fun peek(): List<RawLogLine> = synchronized(lines) { lines.toList() }

        override suspend fun stop(): List<RawLogLine> = withContext(Dispatchers.IO) {
            val exited = !process.isAlive
            process.destroy()
            if (!process.waitFor(3, TimeUnit.SECONDS)) process.destroyForcibly()
            reader.join(3_000)
            val kept = synchronized(lines) { lines.toList() }
            if (exited && kept.isEmpty()) throw SnapshotException("adb logcat stopped (exit ${process.exitValue()}). Check the USB cable and USB debugging.")
            kept
        }
    }

    /** `idevicesyslog` streams the iPhone's log while the run goes; the wallet process's lines are kept. */
    private class IosLog(private val process: Process) : PhoneLogRecording {
        override val source = "idevicesyslog"
        private val lines = mutableListOf<RawLogLine>()
        /** Whether the last line that started a message was the wallet's: its continuation lines go with it. */
        private var lastKept = false
        private val reader = thread(isDaemon = true, name = "idevicesyslog") {
            process.inputStream.bufferedReader().useLines { all ->
                all.forEach { line ->
                    val m = SYSLOG.find(line)
                    synchronized(lines) {
                        if (m == null) {
                            // A message over several lines: the rest goes with the line kept before it.
                            val last = lines.lastOrNull()
                            if (lastKept && last != null && line.isNotBlank()) {
                                lines[lines.size - 1] = RawLogLine(last.atMillis, last.level, last.tag, last.text + " " + line.trim())
                            }
                            return@forEach
                        }
                        val (name, lib, level, text) = m.destructured
                        lastKept = WalletLog.keepIos(name)
                        if (!lastKept) return@forEach
                        lines += RawLogLine(System.currentTimeMillis(), LEVELS[level] ?: level, if (lib.isEmpty()) name else "$name($lib)", text)
                    }
                }
            }
        }

        override fun peek(): List<RawLogLine> = synchronized(lines) { lines.toList() }

        override suspend fun stop(): List<RawLogLine> = withContext(Dispatchers.IO) {
            val exited = !process.isAlive
            process.destroy()
            if (!process.waitFor(3, TimeUnit.SECONDS)) process.destroyForcibly()
            reader.join(3_000)
            val kept = synchronized(lines) { lines.toList() }
            if (exited && kept.isEmpty()) {
                val err = process.errorStream.readBytes().decodeToString().trim()
                throw SnapshotException("idevicesyslog stopped: ${err.ifEmpty { "exit ${process.exitValue()}" }}. Unlock the iPhone and trust this computer.")
            }
            kept
        }

        companion object {
            fun start(udid: String): IosLog {
                val tool = Tools.find("idevicesyslog")
                    ?: throw SnapshotException("iPhone logs need idevicesyslog: run `brew install libimobiledevice`")
                val process = try {
                    ProcessBuilder(tool, "-u", udid, "--no-colors").start()
                } catch (e: Exception) {
                    throw SnapshotException("Could not start idevicesyslog: ${e.message}")
                }
                return IosLog(process)
            }

            private val LEVELS = mapOf("Debug" to "D", "Info" to "I", "Notice" to "I", "Warning" to "W", "Error" to "E", "Fault" to "F")
        }
    }

    private companion object {
        /** `-v epoch`: "  1797513170.915  26669  26669 V FlowEventsImpl: text". */
        val LOGCAT = Regex("""^\s*(\d+\.\d+)\s+\d+\s+\d+\s+([VDIWEF])\s+(.+?): (.*)$""")

        /** "Dec 17 14:00:01.123456 wero INT(WalletAgent)[123] <Notice>: text": process names can hold spaces. */
        val SYSLOG = Regex("""^\w{3}\s+\d+ [\d:.]+ (.+?)(?:\(([^)]*)\))?\[\d+\] <(\w+)>: ?(.*)$""")

        fun epochMillis(text: String): Long? {
            val parts = text.trim().split('.')
            val seconds = parts[0].toLongOrNull() ?: return null
            val ms = parts.getOrNull(1)?.take(3)?.padEnd(3, '0')?.toLongOrNull() ?: 0
            return seconds * 1000 + ms
        }
    }
}
