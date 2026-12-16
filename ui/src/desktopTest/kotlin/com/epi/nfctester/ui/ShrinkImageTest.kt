package com.epi.nfctester.ui

import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Surface
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShrinkImageTest {
    private fun png(w: Int, h: Int) = Surface.makeRasterN32Premul(w, h).makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes

    @Test
    fun theLongestSideIsScaledDownAndTheImageIsAJpeg() {
        val out = assertNotNull(shrinkImage(png(1080, 2400), 1024))
        assertTrue(out[0] == 0xFF.toByte() && out[1] == 0xD8.toByte(), "JPEG")
        val img = Image.makeFromEncoded(out)
        assertEquals(461 to 1024, img.width to img.height)
        val small = Image.makeFromEncoded(assertNotNull(shrinkImage(png(300, 200), 1024)))
        assertEquals(300 to 200, small.width to small.height, "never scaled up")
        assertNull(shrinkImage(byteArrayOf(1, 2, 3), 1024))
    }
}
