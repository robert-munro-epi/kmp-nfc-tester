package com.epi.nfctester.camera

import io.ktor.network.selector.SelectorManager
import io.ktor.network.sockets.InetSocketAddress
import io.ktor.network.sockets.ServerSocket
import io.ktor.network.sockets.Socket
import io.ktor.network.sockets.aSocket
import io.ktor.network.sockets.openReadChannel
import io.ktor.network.sockets.openWriteChannel
import io.ktor.utils.io.ByteReadChannel
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.readByteArray
import io.ktor.utils.io.readUTF8Line
import io.ktor.utils.io.writeFully
import io.ktor.utils.io.writeStringUtf8
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/**
 * The camera phone protocol (06-ui-ux.md section 2.12): one TCP connection per request, one text line each way.
 *
 * - `PING` -> `OK <model>`
 * - `SHOOT` -> `OK <length>` and then length bytes of JPEG
 * - `TIME` -> `OK <epoch ms>`, the phone's clock, to place tapped photos on the tester's clock
 * - `NEXT` -> `OK <epoch ms> <length>` and the JPEG of the oldest photo tapped on the camera phone (removed from the
 *   phone), or `OK NONE`
 * - anything that went wrong -> `ERR <message>`
 */
object CameraProtocol {
    /** Port the camera app listens on, on the phone. The desktop reaches it with adb forward, usbmuxd or Wi-Fi. */
    const val PORT = 38517

    /** Largest photo accepted by the client. */
    const val MAX_PHOTO = 20 * 1024 * 1024

    internal const val MAX_LINE = 1024
}

class CameraException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** A photo taken by tapping the camera phone's screen, at [atMillis] on the phone's clock. */
class TappedPhoto(val atMillis: Long, val jpeg: ByteArray)

/** The camera app side: answers the requests until cancelled. [nextTapped] removes and returns the oldest tapped photo. */
class CameraServer(
    private val model: String,
    private val shoot: suspend () -> ByteArray,
    private val onRequest: (String) -> Unit = {},
    private val nextTapped: () -> TappedPhoto? = { null },
    private val clock: () -> Long = { kotlin.time.Clock.System.now().toEpochMilliseconds() },
) {
    /** Listen on [port] (0: any free one, for tests). [onListening] gets the port. */
    suspend fun run(port: Int = CameraProtocol.PORT, onListening: (Int) -> Unit = {}) {
        val selector = SelectorManager(Dispatchers.IO)
        val server: ServerSocket = aSocket(selector).tcp().bind("0.0.0.0", port)
        try {
            onListening((server.localAddress as InetSocketAddress).port)
            coroutineScope {
                while (true) {
                    val socket = server.accept()
                    launch { serve(socket) }
                }
            }
        } finally {
            server.close()
            selector.close()
        }
    }

    private suspend fun serve(socket: Socket) {
        try {
            val input = socket.openReadChannel()
            val output = socket.openWriteChannel(autoFlush = false)
            val line = withTimeout(5_000) { input.readUTF8Line(CameraProtocol.MAX_LINE) }?.trim() ?: return
            onRequest(line)
            when (line.uppercase()) {
                "PING" -> output.line("OK $model")
                "TIME" -> output.line("OK ${clock()}")
                "NEXT" -> {
                    val photo = nextTapped()
                    if (photo == null) {
                        output.line("OK NONE")
                    } else {
                        output.writeStringUtf8("OK ${photo.atMillis} ${photo.jpeg.size}\n")
                        output.writeFully(photo.jpeg)
                        output.flush()
                    }
                }
                "SHOOT" -> {
                    val jpeg = try {
                        shoot()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        output.line("ERR ${e.message ?: "the camera could not take the photo"}")
                        return
                    }
                    output.writeStringUtf8("OK ${jpeg.size}\n")
                    output.writeFully(jpeg)
                    output.flush()
                }
                else -> output.line("ERR unknown request $line")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // The client went away; nothing to tell anyone.
        } finally {
            socket.close()
        }
    }

    private suspend fun ByteWriteChannel.line(text: String) {
        writeStringUtf8(text.replace('\n', ' ') + "\n")
        flush()
    }
}

/** The tester side: one request to a camera app at [host]:[port]. */
object CameraClient {
    /** The phone model, or throws [CameraException] when no camera app answers. */
    suspend fun ping(host: String, port: Int, timeoutMillis: Long = 1_500): String =
        request(host, port, "PING", timeoutMillis) { header, _ -> header }

    /** A JPEG photo. */
    suspend fun shoot(host: String, port: Int, timeoutMillis: Long = 8_000): ByteArray =
        request(host, port, "SHOOT", timeoutMillis) { header, input ->
            val length = header.toIntOrNull()?.takeIf { it in 1..CameraProtocol.MAX_PHOTO }
                ?: throw CameraException("bad answer from the camera app: OK $header")
            input.readByteArray(length)
        }

    /** The phone's clock, epoch ms. */
    suspend fun time(host: String, port: Int, timeoutMillis: Long = 1_500): Long =
        request(host, port, "TIME", timeoutMillis) { header, _ ->
            header.toLongOrNull() ?: throw CameraException("bad answer from the camera app: OK $header")
        }

    /** The oldest photo tapped on the camera phone, or null when there is none. */
    suspend fun next(host: String, port: Int, timeoutMillis: Long = 8_000): TappedPhoto? =
        request(host, port, "NEXT", timeoutMillis) { header, input ->
            if (header == "NONE") return@request null
            val parts = header.split(' ')
            val at = parts.getOrNull(0)?.toLongOrNull()
            val length = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..CameraProtocol.MAX_PHOTO }
            if (at == null || length == null) throw CameraException("bad answer from the camera app: OK $header")
            TappedPhoto(at, input.readByteArray(length))
        }

    private suspend fun <T> request(
        host: String,
        port: Int,
        command: String,
        timeoutMillis: Long,
        read: suspend (String, ByteReadChannel) -> T,
    ): T {
        val selector = SelectorManager(Dispatchers.IO)
        try {
            return withTimeout(timeoutMillis) {
                aSocket(selector).tcp().connect(host, port).use { socket ->
                    val input = socket.openReadChannel()
                    val output = socket.openWriteChannel(autoFlush = true)
                    output.writeStringUtf8("$command\n")
                    val answer = input.readUTF8Line(CameraProtocol.MAX_LINE)
                        ?: throw CameraException("no camera app at $host:$port")
                    when {
                        answer.startsWith("OK ") -> read(answer.removePrefix("OK ").trim(), input)
                        answer.startsWith("ERR") -> throw CameraException(answer.removePrefix("ERR").trim())
                        else -> throw CameraException("not a camera app at $host:$port")
                    }
                }
            }
        } catch (e: CameraException) {
            throw e
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            throw CameraException("the camera app at $host:$port did not answer in time", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            throw CameraException("no camera app at $host:$port (${e.message ?: e::class.simpleName})", e)
        } finally {
            selector.close()
        }
    }
}
