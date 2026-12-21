package com.epi.nfctester.desktop

import com.epi.nfctester.ui.ConnectedPhone
import com.epi.nfctester.ui.PhoneFinder
import com.epi.nfctester.ui.PhoneModels
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.SocketChannel

/**
 * Names the phones on USB: Android phones through adb (`getprop`), iPhones through usbmuxd and lockdownd
 * (model and iOS version, which an iPhone gives without pairing). Phones that do not answer are left out.
 */
class UsbPhoneFinder : PhoneFinder {
    override suspend fun phones(): List<ConnectedPhone> = withContext(Dispatchers.IO) {
        coroutineScope {
            val android = async { android() }
            val ios = async { iphones() }
            listOf(android, ios).awaitAll().flatten()
        }
    }

    private suspend fun android(): List<ConnectedPhone> {
        if (Tools.adb() == null) return emptyList()
        val serials = runCatching { Tools.adb(listOf("devices")).decodeToString() }.getOrDefault("")
            .lines().drop(1).map { it.trim().split(Regex("\\s+")) }.filter { it.size >= 2 && it[1] == "device" }.map { it[0] }
        return serials.mapNotNull { serial ->
            val props = runCatching {
                Tools.adb(listOf("-s", serial, "shell", "getprop ro.product.marketname; getprop ro.product.manufacturer; getprop ro.product.model; getprop ro.build.version.release"))
                    .decodeToString().lines().map { it.trim() }
            }.getOrNull() ?: return@mapNotNull null
            val p = props + List(4) { "" }
            ConnectedPhone("adb:$serial", PhoneModels.androidName(p[0], p[1], p[2]), "Android", p[3])
        }
    }

    private suspend fun iphones(): List<ConnectedPhone> {
        if (!Usbmux.available) return emptyList()
        val devices = runCatching { Usbmux.devices() }.getOrDefault(emptyList())
        return devices.mapNotNull { d ->
            val values = withTimeoutOrNull(3_000) {
                runInterruptible { runCatching { Lockdown.values(d.id, listOf("ProductType", "ProductVersion")) }.getOrNull() }
            } ?: return@mapNotNull null
            val type = values["ProductType"] ?: return@mapNotNull null
            ConnectedPhone("ios:${d.serial}", PhoneModels.iPhoneName(type), "iOS", values["ProductVersion"].orEmpty())
        }
    }
}

/** lockdownd (port 62078 on the iPhone, through usbmuxd): plist requests, each a 4 byte big endian length and XML. */
internal object Lockdown {
    private const val PORT = 62078

    fun values(deviceId: Int, keys: List<String>): Map<String, String> = Usbmux.connect(deviceId, PORT).use { ch ->
        keys.mapNotNull { key ->
            send(ch, request(key))
            val reply = receive(ch)
            Regex("<key>Value</key>\\s*<string>([^<]*)</string>").find(reply)?.groupValues?.get(1)?.let { key to it }
        }.toMap()
    }

    private fun request(key: String) = """
        <?xml version="1.0" encoding="UTF-8"?>
        <!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
        <plist version="1.0"><dict>
        <key>Label</key><string>nfc-tester</string>
        <key>Request</key><string>GetValue</string>
        <key>Key</key><string>$key</string>
        </dict></plist>
    """.trimIndent()

    private fun send(ch: SocketChannel, plist: String) {
        val body = plist.encodeToByteArray()
        val buf = ByteBuffer.allocate(4 + body.size).putInt(body.size).put(body).flip()
        while (buf.hasRemaining()) ch.write(buf)
    }

    private fun receive(ch: SocketChannel): String {
        val length = readFully(ch, 4).getInt(0)
        if (length <= 0 || length > 1 shl 20) throw IOException("bad lockdownd reply")
        return String(readFully(ch, length).array(), Charsets.UTF_8)
    }

    private fun readFully(ch: SocketChannel, n: Int): ByteBuffer {
        val buf = ByteBuffer.allocate(n)
        while (buf.hasRemaining()) if (ch.read(buf) < 0) throw IOException("lockdownd closed the connection")
        return buf
    }
}
