package com.epi.nfctester.ui

import com.epi.nfctester.camera.CameraServer
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class ProtocolCameraLinkTest {
    @Test
    fun findsTheCameraAppAtTheWifiAddressAndShoots() = runBlocking {
        val port = CompletableDeferred<Int>()
        val server = launch { CameraServer("iPhone 15", shoot = { byteArrayOf(1, 2, 3) }).run(0) { port.complete(it) } }
        try {
            val link = ProtocolCameraLink()
            assertEquals(emptyList(), link.cameras().map { it.name })

            link.address = "127.0.0.1:${port.await()}"
            val cam = link.cameras().single()
            assertEquals("iPhone 15", cam.name)
            assertContentEquals(byteArrayOf(1, 2, 3), link.shoot(cam.id))

            link.address = "127.0.0.1:1"
            val e = assertFailsWith<SnapshotException> { link.cameras() }
            assertTrue(e.message!!.startsWith("no camera app at 127.0.0.1:1"), e.message)
        } finally {
            server.cancel()
        }
    }
}
