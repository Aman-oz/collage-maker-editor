package org.example.project.ui.phototools

import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PhotoEncodersTest {

    private fun gradient(w: Int, h: Int, alpha: Boolean = false): IntArray = IntArray(w * h) { i ->
        val x = i % w
        val y = i / w
        val a = if (alpha && x < w / 4) 0 else 0xFF
        (a shl 24) or ((x * 255 / (w - 1)) shl 16) or ((y * 255 / (h - 1)) shl 8) or ((x + y) and 0xFF)
    }

    @Test
    fun qoiRoundTripsExactly() {
        val random = Random(7)
        val w = 37
        val h = 23
        // Runs, small and large differences, repeats from the index and alpha changes.
        val pixels = IntArray(w * h) { i ->
            when (i % 9) {
                0, 1, 2 -> 0xFF102030.toInt()
                3 -> 0xFF112131.toInt()
                4 -> 0x80FF00FF.toInt()
                else -> random.nextInt()
            }
        }
        val bytes = encodeQoi(pixels, w, h)
        assertContentEquals(pixels, decodeQoi(bytes))
    }

    @Test
    fun gifLzwRoundTripsAcrossCodeSizeChangesAndResets() {
        val random = Random(3)
        // Enough varied data to grow the code size to 12 bits and emit a Clear.
        val indices = ByteArray(60_000) { (if (it % 5 == 0) random.nextInt(256) else (it / 7) % 256).toByte() }
        assertContentEquals(indices, lzwDecode(lzwEncode(indices, 8), 8))
        val small = ByteArray(500) { (it % 3).toByte() }
        assertContentEquals(small, lzwDecode(lzwEncode(small, 2), 2))
    }

    @Test
    fun gifIsWellFormed() {
        val w = 40
        val h = 30
        val bytes = encodeGif(gradient(w, h, alpha = true), w, h, quality = 100)
        assertEquals("GIF89a", bytes.copyOfRange(0, 6).decodeToString())
        assertEquals(w, u16(bytes, 6))
        assertEquals(h, u16(bytes, 8))
        assertEquals(0x3B, bytes.last().toInt() and 0xFF)
    }

    @Test
    fun wuPaletteIsExactForFewColours() {
        val colors = intArrayOf(0xFFFF0000.toInt(), 0xFF00FF00.toInt(), 0xFF0000FF.toInt(), 0xFFFFFFFF.toInt())
        val pixels = IntArray(400) { colors[it % 4] }
        val q = quantize(pixels, 20, 20, 16, Dither.None)
        assertTrue(q.palette.size <= 16)
        assertContentEquals(pixels, q.mapped)
    }

    @Test
    fun quantisedPaletteRespectsTheLimitAndKeepsTransparency() {
        val pixels = gradient(64, 64, alpha = true)
        val q = quantize(pixels, 64, 64, 32, Dither.JarvisJudiceNinke)
        assertTrue(q.palette.size <= 32)
        for (i in pixels.indices) if ((pixels[i] ushr 24) == 0) assertEquals(0, q.mapped[i] ushr 24)
    }

    @Test
    fun imageQuantMseTargetFallsAsQualityRises() {
        assertTrue(qualityToMse(50) > qualityToMse(85))
        assertTrue(qualityToMse(85) > qualityToMse(99))
        assertEquals(0.0, qualityToMse(100))
    }

    @Test
    fun formatsAreSniffedFromTheirBytes() {
        assertEquals(PhotoFormat.Qoi, sniffPhotoFormat(encodeQoi(IntArray(4) { -1 }, 2, 2)))
        assertEquals(PhotoFormat.Gif, sniffPhotoFormat(encodeGif(IntArray(4) { -1 }, 2, 2, 90)))
        assertEquals(PhotoFormat.Tiff, sniffPhotoFormat("II*\u0000".encodeToByteArray()))
        assertEquals(PhotoFormat.Ico, sniffPhotoFormat(byteArrayOf(0, 0, 1, 0, 1, 0)))
    }

    @Test
    fun convertOffersImageToolboxsTwelveFormats() {
        assertEquals(
            listOf("JPG", "PNG", "WEBP", "AVIF", "HEIC", "JXL", "BMP", "JPEG 2000", "TIFF", "QOI", "ICO", "GIF"),
            ConvertFormats.map { it.label },
        )
        // Saved settings keep the format as its ordinal: the first four must not move.
        assertEquals(listOf(0, 1, 2, 3), listOf(PhotoFormat.Jpeg, PhotoFormat.Png, PhotoFormat.Webp, PhotoFormat.Heic).map { it.ordinal })
    }

    // ---- reference decoders --------------------------------------------------------------------

    private fun u16(b: ByteArray, at: Int) = (b[at].toInt() and 0xFF) or ((b[at + 1].toInt() and 0xFF) shl 8)

    private fun decodeQoi(bytes: ByteArray): IntArray {
        fun u8(i: Int) = bytes[i].toInt() and 0xFF
        val w = (u8(4) shl 24) or (u8(5) shl 16) or (u8(6) shl 8) or u8(7)
        val h = (u8(8) shl 24) or (u8(9) shl 16) or (u8(10) shl 8) or u8(11)
        val out = IntArray(w * h)
        val index = IntArray(64)
        var r = 0; var g = 0; var b = 0; var a = 255
        var p = 14
        var run = 0
        for (i in out.indices) {
            if (run > 0) {
                run--
            } else {
                val b1 = u8(p++)
                when {
                    b1 == 0xFE -> { r = u8(p++); g = u8(p++); b = u8(p++) }
                    b1 == 0xFF -> { r = u8(p++); g = u8(p++); b = u8(p++); a = u8(p++) }
                    b1 shr 6 == 0 -> { val c = index[b1]; a = c ushr 24; r = (c shr 16) and 0xFF; g = (c shr 8) and 0xFF; b = c and 0xFF }
                    b1 shr 6 == 1 -> { r = (r + ((b1 shr 4) and 3) - 2) and 0xFF; g = (g + ((b1 shr 2) and 3) - 2) and 0xFF; b = (b + (b1 and 3) - 2) and 0xFF }
                    b1 shr 6 == 2 -> {
                        val b2 = u8(p++)
                        val vg = (b1 and 0x3F) - 32
                        r = (r + vg - 8 + ((b2 shr 4) and 0xF)) and 0xFF; g = (g + vg) and 0xFF; b = (b + vg - 8 + (b2 and 0xF)) and 0xFF
                    }
                    else -> run = b1 and 0x3F
                }
                val c = (a shl 24) or (r shl 16) or (g shl 8) or b
                index[(r * 3 + g * 5 + b * 7 + a * 11) % 64] = c
            }
            out[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        return out
    }

    /** A straightforward GIF LZW decoder, as viewers implement it. */
    private fun lzwDecode(data: ByteArray, minCode: Int): ByteArray {
        val clear = 1 shl minCode
        val end = clear + 1
        var codeSize = minCode + 1
        var bitPos = 0
        fun read(): Int {
            var v = 0
            for (k in 0 until codeSize) {
                val byte = data[(bitPos + k) / 8].toInt() and 0xFF
                v = v or (((byte shr ((bitPos + k) % 8)) and 1) shl k)
            }
            bitPos += codeSize
            return v
        }
        val dict = ArrayList<ByteArray>()
        fun reset() { dict.clear(); for (i in 0 until clear) dict += byteArrayOf(i.toByte()); dict += ByteArray(0); dict += ByteArray(0); codeSize = minCode + 1 }
        reset()
        val out = ArrayList<Byte>()
        var prev: ByteArray? = null
        while (true) {
            val code = read()
            if (code == clear) { reset(); prev = null; continue }
            if (code == end) break
            val entry = when {
                code < dict.size -> dict[code]
                else -> prev!! + prev[0]
            }
            entry.forEach { out += it }
            if (prev != null && dict.size < 4096) dict += prev + entry[0]
            if (dict.size == (1 shl codeSize) && codeSize < 12) codeSize++
            prev = entry
        }
        return out.toByteArray()
    }
}
