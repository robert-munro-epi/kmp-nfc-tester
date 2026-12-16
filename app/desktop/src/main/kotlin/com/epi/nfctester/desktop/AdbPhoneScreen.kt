package com.epi.nfctester.desktop

import com.epi.nfctester.ui.PhoneDevice
import com.epi.nfctester.ui.PhoneScreen
import com.epi.nfctester.ui.PhoneShot
import com.epi.nfctester.ui.SnapshotException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import javax.imageio.ImageIO

/** Screenshots of the phone under test with `adb exec-out screencap -p` (06-ui-ux.md section 2.12). */
class AdbPhoneScreen : PhoneScreen {
    override val label: String get() = "adb"

    override suspend fun devices(): List<PhoneDevice> = withContext(Dispatchers.IO) {
        val out = run(listOf("devices", "-l")).decodeToString()
        out.lines().drop(1).mapNotNull { line ->
            val parts = line.trim().split(Regex("\\s+"))
            if (parts.size < 2) return@mapNotNull null
            val model = parts.firstOrNull { it.startsWith("model:") }?.removePrefix("model:")?.replace('_', ' ')
            val problem = when (parts[1]) {
                "device" -> null
                "unauthorized" -> "allow USB debugging on the phone"
                else -> parts[1]
            }
            PhoneDevice(parts[0], model ?: parts[0], problem)
        }
    }

    override suspend fun capture(serial: String): PhoneShot = withContext(Dispatchers.IO) {
        val png = run(listOf("-s", serial, "exec-out", "screencap", "-p"))
        if (png.size < 8 || png[1] != 'P'.code.toByte() || png[2] != 'N'.code.toByte()) {
            throw SnapshotException("adb did not return an image: ${png.decodeToString().take(200).trim()}")
        }
        PhoneShot(png, blank(png))
    }

    private fun run(args: List<String>): ByteArray = Tools.adb(args)

    /** Samples a grid of pixels: a secure window comes back all black. */
    private fun blank(png: ByteArray): Boolean {
        val image = runCatching { ImageIO.read(ByteArrayInputStream(png)) }.getOrNull() ?: return false
        for (y in 0 until 20) for (x in 0 until 20) {
            val rgb = image.getRGB(x * (image.width - 1) / 19, y * (image.height - 1) / 19) and 0xFFFFFF
            if (rgb != 0) return false
        }
        return true
    }
}
