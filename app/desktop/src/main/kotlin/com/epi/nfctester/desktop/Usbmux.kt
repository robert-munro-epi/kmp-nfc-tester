package com.epi.nfctester.desktop

import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.StandardProtocolFamily
import java.net.UnixDomainSocketAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.channels.SocketChannel
import java.nio.file.Files
import java.nio.file.Path

/**
 * The macOS usbmuxd daemon (/var/run/usbmuxd), which every Mac runs for iPhones on USB: lists the iPhones and opens
 * a TCP connection to a port on one of them. Nothing needs installing.
 */
internal object Usbmux {
    private val socket: Path = Path.of("/var/run/usbmuxd")

    class Device(val id: Int, val serial: String)

    val available: Boolean get() = Files.exists(socket)

    /** The iPhones on USB. */
    fun devices(): List<Device> {
        val reply = open().use { ch ->
            send(ch, message("ListDevices"))
            receive(ch)
        }
        return reply.split("<dict>").drop(1).mapNotNull { entry ->
            if (!entry.contains("<string>USB</string>")) return@mapNotNull null
            val id = Regex("<key>DeviceID</key>\\s*<integer>(\\d+)</integer>").find(entry)?.groupValues?.get(1)?.toInt()
            val serial = Regex("<key>SerialNumber</key>\\s*<string>([^<]+)</string>").find(entry)?.groupValues?.get(1)
            if (id != null && serial != null) Device(id, serial) else null
        }.distinctBy { it.id }
    }

    /** A raw tunnel to [port] on the device, or an IOException (refused: the camera app is not open). */
    fun connect(deviceId: Int, port: Int): SocketChannel {
        val ch = open()
        try {
            val swapped = ((port and 0xff) shl 8) or ((port shr 8) and 0xff)
            send(ch, message("Connect", "<key>DeviceID</key><integer>$deviceId</integer><key>PortNumber</key><integer>$swapped</integer>"))
            val reply = receive(ch)
            val result = Regex("<key>Number</key>\\s*<integer>(\\d+)</integer>").find(reply)?.groupValues?.get(1)?.toInt()
            if (result != 0) throw IOException(if (result == 3) "connection refused on the iPhone" else "usbmuxd error $result")
            return ch
        } catch (e: Exception) {
            ch.close()
            throw e
        }
    }

    private fun open(): SocketChannel = SocketChannel.open(StandardProtocolFamily.UNIX).apply {
        connect(UnixDomainSocketAddress.of(socket))
    }

    private fun message(type: String, extra: String = "") = """
        <?xml version="1.0" encoding="UTF-8"?>
        <!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
        <plist version="1.0"><dict>
        <key>MessageType</key><string>$type</string>
        <key>ClientVersionString</key><string>nfc-tester</string>
        <key>ProgName</key><string>nfc-tester</string>
        $extra
        </dict></plist>
    """.trimIndent()

    private fun send(ch: SocketChannel, plist: String) {
        val body = plist.encodeToByteArray()
        val buf = ByteBuffer.allocate(16 + body.size).order(ByteOrder.LITTLE_ENDIAN)
        buf.putInt(16 + body.size).putInt(1).putInt(8).putInt(1).put(body).flip()
        while (buf.hasRemaining()) ch.write(buf)
    }

    private fun receive(ch: SocketChannel): String {
        val header = readFully(ch, 16).order(ByteOrder.LITTLE_ENDIAN)
        val length = header.getInt(0)
        if (length < 16 || length > 4 shl 20) throw IOException("bad usbmuxd reply")
        val body = readFully(ch, length - 16)
        return String(body.array(), Charsets.UTF_8)
    }

    private fun readFully(ch: SocketChannel, n: Int): ByteBuffer {
        val buf = ByteBuffer.allocate(n)
        while (buf.hasRemaining()) if (ch.read(buf) < 0) throw IOException("usbmuxd closed the connection")
        return buf
    }
}

/** A loopback port that forwards each connection to [remotePort] on the iPhone [deviceId], through usbmuxd. */
internal class UsbmuxBridge(val deviceId: Int, private val remotePort: Int) : AutoCloseable {
    private val server = ServerSocket(0, 8, InetAddress.getLoopbackAddress())
    val port: Int get() = server.localPort

    init {
        thread("usbmux-accept-$deviceId") {
            while (!server.isClosed) {
                val client = try { server.accept() } catch (_: IOException) { break }
                thread("usbmux-conn-$deviceId") { forward(client) }
            }
        }
    }

    private fun forward(client: Socket) {
        val phone = try {
            Usbmux.connect(deviceId, remotePort)
        } catch (_: Exception) {
            client.close()
            return
        }
        // Separate threads per direction; SocketChannel reads and writes do not block each other.
        val up = thread("usbmux-up-$deviceId") {
            runCatching {
                val buf = ByteBuffer.allocate(16 * 1024)
                val input = client.getInputStream()
                while (true) {
                    val n = input.read(buf.array())
                    if (n < 0) break
                    buf.clear().limit(n)
                    while (buf.hasRemaining()) phone.write(buf)
                }
                phone.shutdownOutput()
            }
        }
        runCatching {
            val out = client.getOutputStream()
            val buf = ByteBuffer.allocate(16 * 1024)
            while (true) {
                buf.clear()
                if (phone.read(buf) < 0) break
                out.write(buf.array(), 0, buf.position())
            }
            out.flush()
        }
        runCatching { client.close() }
        up.join(2_000)
        runCatching { phone.close() }
    }

    override fun close() {
        runCatching { server.close() }
    }

    private fun thread(name: String, body: () -> Unit) = Thread(body, name).apply { isDaemon = true; start() }
}
