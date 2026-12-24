package org.example.project.ui.phototools

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PngLossyTest {

    /** A noisy 64×48 gradient: far more than 256 colours. */
    private val w = 64
    private val h = 48
    private val pixels = IntArray(w * h) { i ->
        val x = i % w; val y = i / w
        val n = (i * 2654435761L).toInt() ushr 27
        (0xFF shl 24) or (((x * 4 + n) and 0xFF) shl 16) or (((y * 5 + n) and 0xFF) shl 8) or ((x * y + n) and 0xFF)
    }

    /** IHDR's colour type byte (signature 8 + length 4 + "IHDR" 4 + width 4 + height 4 + depth 1). */
    private fun colorType(png: ByteArray) = png[25].toInt()

    @Test
    fun pngLossyAlwaysWritesAPalettePng() {
        // 512 was ImageToolbox's default; it is capped at 256 so the file stays a palette PNG.
        for (colors in listOf(2, 16, 256, 512, 1024)) {
            val png = pngLossy(pixels, w, h, colors, PngLossyDefaultEffort).bytes
            assertEquals(3, colorType(png), "colour type for $colors colours")
        }
    }

    @Test
    fun pngLossyIsNoBiggerThanItsTrueColourEquivalent() {
        val lossy = pngLossy(pixels, w, h, PngLossyDefaultColors, 9).bytes.size
        val lossless = oxiPng(pixels, w, h, 0).bytes.size
        assertTrue(lossy < lossless, "lossy $lossy should be smaller than lossless $lossless")
    }

    @Test
    fun theDefaultFitsAPalette() {
        assertEquals(256, PngLossyDefaultColors)
        assertEquals(256, PngLossyColorsRange.last)
    }
}
