package org.example.project.ui.common

import androidx.compose.ui.graphics.ImageBitmap

/**
 * Wraps packed `0xAARRGGBB` [pixels] (the layout `ImageBitmap.readPixels` produces) in a new
 * [ImageBitmap]. Common Compose can read pixels but offers no way to write them, hence the actuals.
 */
internal expect fun imageBitmapFromArgb(pixels: IntArray, width: Int, height: Int): ImageBitmap

/**
 * This bitmap, or a copy of it, whose pixels `readPixels` can read. A capture of the screen is a
 * hardware bitmap on Android, which can't be read back; a Skia bitmap always can.
 */
internal expect fun ImageBitmap.toReadable(): ImageBitmap

/**
 * Whether any pixel is less than fully opaque (a masked or rotated crop's cut-away corners, say),
 * so the export must be a PNG rather than a JPEG. Reads the bitmap a band of rows at a time and
 * stops at the first see-through pixel.
 */
internal fun ImageBitmap.hasTransparency(): Boolean {
    val readable = toReadable()
    val bandRows = 64
    val buffer = IntArray(width * bandRows)
    var top = 0
    while (top < height) {
        val rows = minOf(bandRows, height - top)
        readable.readPixels(buffer, startX = 0, startY = top, width = width, height = rows)
        for (i in 0 until width * rows) {
            if (buffer[i] ushr 24 != 0xFF) return true
        }
        top += rows
    }
    return false
}
