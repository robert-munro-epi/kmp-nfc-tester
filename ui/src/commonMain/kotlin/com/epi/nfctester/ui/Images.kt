package com.epi.nfctester.ui

import androidx.compose.ui.graphics.ImageBitmap

internal expect fun ImageBitmap.encodePng(): ByteArray?

internal expect fun decodeImage(bytes: ByteArray): ImageBitmap?

/**
 * Scales an encoded image so its longest side is at most [maxSide] (never up) and encodes it as JPEG at
 * [quality]. Null when it cannot be decoded.
 */
internal expect fun shrinkImage(bytes: ByteArray, maxSide: Int, quality: Int = 80): ByteArray?

/** Size snapshot images are stored at (06-ui-ux.md section 2.12); smaller images cost fewer AI tokens when a report is read by one. */
enum class SnapshotSize(val maxSide: Int?, val label: String) {
    FULL(null, "Full size (PNG)"),
    LARGE(1568, "Large, 1568 px"),
    MEDIUM(1024, "Medium, 1024 px"),
    SMALL(768, "Small, 768 px"),
}
