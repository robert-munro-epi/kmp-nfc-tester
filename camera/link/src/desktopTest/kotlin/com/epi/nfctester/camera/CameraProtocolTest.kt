package com.epi.nfctester.camera

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue

class CameraProtocolTest {
    @Test
    fun pingAndShootOverLoopback() = runBlocking {
        val photo = ByteArray(300_000) { it.toByte() }
        var fail = false
        val port = CompletableDeferred<Int>()
        val tapped = ArrayDeque(listOf(TappedPhoto(1_000L, byteArrayOf(5, 6))))
        val server = launch {
            CameraServer(
                "Moto g",
                shoot = { if (fail) error("camera is closed") else photo },
                nextTapped = { tapped.removeFirstOrNull() },
                clock = { 42L },
            ).run(0) { port.complete(it) }
        }
        val p = port.await()
        try {
            assertEquals("Moto g", CameraClient.ping("127.0.0.1", p))
            assertContentEquals(photo, CameraClient.shoot("127.0.0.1", p))
            assertEquals(42L, CameraClient.time("127.0.0.1", p))
            val first = CameraClient.next("127.0.0.1", p)!!
            assertEquals(1_000L, first.atMillis)
            assertContentEquals(byteArrayOf(5, 6), first.jpeg)
            assertEquals(null, CameraClient.next("127.0.0.1", p))
            fail = true
            val e = assertFailsWith<CameraException> { CameraClient.shoot("127.0.0.1", p) }
            assertEquals("camera is closed", e.message)
        } finally {
            server.cancel()
        }
        val gone = assertFailsWith<CameraException> { CameraClient.ping("127.0.0.1", p) }
        assertTrue(gone.message!!.startsWith("no camera app"), gone.message)
    }
}
