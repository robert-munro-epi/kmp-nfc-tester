package com.epi.nfctester.ui

import com.epi.nfctester.camera.CameraClient
import com.epi.nfctester.camera.CameraException
import com.epi.nfctester.camera.CameraProtocol
import com.epi.nfctester.camera.TappedPhoto
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** Where a camera app may be listening. [key]: stable over searches, for example "adb:SERIAL". */
class CameraEndpoint(val key: String, val host: String, val port: Int, val via: String, val adbSerial: String? = null)

/**
 * [CameraLink] over the camera protocol (camera/link): the Wi-Fi [address], plus the camera phones on USB that
 * [usb] forwards to a local port (desktop: adb forward, usbmuxd). [hint]: why a phone on USB cannot be reached, shown
 * when no camera app answers.
 */
class ProtocolCameraLink(
    private val usb: suspend () -> List<CameraEndpoint> = { emptyList() },
    private val hint: suspend () -> String? = { null },
) : CameraLink {
    override var address: String = ""
    private var found = mapOf<String, CameraEndpoint>()

    override suspend fun cameras(): List<CameraDevice> {
        val wifi = wifiEndpoint()
        val endpoints = usb() + listOfNotNull(wifi)
        val answers = coroutineScope {
            endpoints.map { e -> async { e to runCatching { CameraClient.ping(e.host, e.port) } } }.awaitAll()
        }
        val ok = answers.mapNotNull { (e, r) -> r.getOrNull()?.let { e to it } }
        found = ok.associate { (e, _) -> e.key to e }
        if (ok.isEmpty()) hint()?.let { throw SnapshotException(it) }
        if (ok.isEmpty() && wifi != null) {
            throw SnapshotException(answers.last().second.exceptionOrNull()?.message ?: "no camera app at ${address.trim()}")
        }
        return ok.map { (e, model) -> CameraDevice(e.key, model, e.via, e.adbSerial) }
    }

    override suspend fun shoot(id: String): ByteArray = call(id) { CameraClient.shoot(host, port) }

    override suspend fun clock(id: String): Long = call(id) { CameraClient.time(host, port) }

    override suspend fun next(id: String): TappedPhoto? = call(id) { CameraClient.next(host, port) }

    private suspend fun <T> call(id: String, request: suspend CameraEndpoint.() -> T): T {
        val e = found[id] ?: throw SnapshotException("the camera phone is no longer connected")
        return try {
            e.request()
        } catch (ex: CameraException) {
            throw SnapshotException(ex.message ?: "the camera app did not answer")
        }
    }

    private fun wifiEndpoint(): CameraEndpoint? {
        val a = address.trim().ifEmpty { return null }
        val host = a.substringBeforeLast(':', a)
        val port = if (':' in a) a.substringAfterLast(':').toIntOrNull()
            ?: throw SnapshotException("the camera phone address should be host or host:port, not $a") else CameraProtocol.PORT
        return CameraEndpoint("wifi:$host:$port", host, port, "Wi-Fi $host")
    }
}
