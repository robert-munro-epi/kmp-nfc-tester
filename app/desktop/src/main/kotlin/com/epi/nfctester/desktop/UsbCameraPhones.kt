package com.epi.nfctester.desktop

import com.epi.nfctester.camera.CameraProtocol
import com.epi.nfctester.ui.CameraEndpoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Camera phones on USB (06-ui-ux.md section 2.12): each adb phone gets `adb forward` to the camera app port, each
 * iPhone a loopback bridge through macOS's usbmuxd. Phones without the camera app just do not answer the ping.
 */
internal class UsbCameraPhones {
    private val bridges = mutableMapOf<String, UsbmuxBridge>()

    suspend fun endpoints(): List<CameraEndpoint> = withContext(Dispatchers.IO) {
        android() + iphones()
    }

    /** Why an iPhone on USB does not answer, when one is plugged in. */
    suspend fun hint(): String? = withContext(Dispatchers.IO) {
        val usb = runCatching { Tools.run("/usr/sbin/ioreg", listOf("-p", "IOUSB", "-l", "-w0"), 5).decodeToString() }.getOrDefault("")
        if (!Regex("\"USB Product Name\" = \"(iPhone|iPad)").containsMatchIn(usb)) return@withContext null
        val seen = runCatching { Usbmux.devices() }.getOrDefault(emptyList())
        if (seen.isEmpty()) {
            "An iPhone is on USB but macOS cannot talk to it yet: unlock it and tap Trust when it asks to trust this computer, then look again."
        } else {
            "An iPhone is on USB, but the camera app does not answer: open NFC Tester Camera on it, keep it unlocked with the app on screen, then look again."
        }
    }
    private fun android(): List<CameraEndpoint> {
        if (Tools.adb() == null) return emptyList()
        val devices = runCatching { Tools.adb(listOf("devices")).decodeToString() }.getOrDefault("")
            .lines().drop(1).map { it.trim().split(Regex("\\s+")) }.filter { it.size >= 2 && it[1] == "device" }.map { it[0] }
        if (devices.isEmpty()) return emptyList()
        val remote = "tcp:${CameraProtocol.PORT}"
        val existing = runCatching { Tools.adb(listOf("forward", "--list")).decodeToString() }.getOrDefault("")
            .lines().map { it.trim().split(Regex("\\s+")) }.filter { it.size == 3 && it[2] == remote }
            .associate { it[0] to it[1].removePrefix("tcp:").toIntOrNull() }
        return devices.mapNotNull { serial ->
            val port = existing[serial] ?: runCatching {
                Tools.adb(listOf("-s", serial, "forward", "tcp:0", remote)).decodeToString().trim().toInt()
            }.getOrNull() ?: return@mapNotNull null
            CameraEndpoint("adb:$serial", "127.0.0.1", port, "USB, adb", adbSerial = serial)
        }
    }

    private fun iphones(): List<CameraEndpoint> {
        if (!Usbmux.available) return emptyList()
        val devices = runCatching { Usbmux.devices() }.getOrDefault(emptyList())
        synchronized(bridges) {
            val serials = devices.map { it.serial }.toSet()
            bridges.keys.filter { it !in serials }.forEach { bridges.remove(it)?.close() }
            return devices.mapNotNull { d ->
                val bridge = bridges[d.serial]?.takeIf { it.deviceId == d.id } ?: runCatching {
                    bridges.remove(d.serial)?.close()
                    UsbmuxBridge(d.id, CameraProtocol.PORT).also { bridges[d.serial] = it }
                }.getOrNull() ?: return@mapNotNull null
                CameraEndpoint("ios:${d.serial}", "127.0.0.1", bridge.port, "USB")
            }
        }
    }
}
