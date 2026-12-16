package com.epi.nfctester.ui

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Color
import org.jetbrains.skia.Image
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import kotlin.math.roundToInt

internal actual fun ImageBitmap.encodePng(): ByteArray? =
    runCatching { Image.makeFromBitmap(asSkiaBitmap()).encodeToData(EncodedImageFormat.PNG)?.bytes }.getOrNull()

internal actual fun decodeImage(bytes: ByteArray): ImageBitmap? =
    runCatching { Image.makeFromEncoded(bytes).toComposeImageBitmap() }.getOrNull()

internal actual fun shrinkImage(bytes: ByteArray, maxSide: Int, quality: Int): ByteArray? = runCatching {
    val image = Image.makeFromEncoded(bytes)
    val scale = minOf(1f, maxSide.toFloat() / maxOf(image.width, image.height))
    val w = maxOf(1, (image.width * scale).roundToInt())
    val h = maxOf(1, (image.height * scale).roundToInt())
    val surface = Surface.makeRasterN32Premul(w, h)
    surface.canvas.clear(Color.WHITE)
    surface.canvas.drawImageRect(image, Rect.makeWH(image.width.toFloat(), image.height.toFloat()), Rect.makeWH(w.toFloat(), h.toFloat()), SamplingMode.LINEAR, null, true)
    surface.makeImageSnapshot().encodeToData(EncodedImageFormat.JPEG, quality)?.bytes
}.getOrNull()
