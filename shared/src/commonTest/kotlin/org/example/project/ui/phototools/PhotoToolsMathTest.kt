package org.example.project.ui.phototools

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PhotoToolsMathTest {
    private val photo = PixelSize(4000, 3000)

    @Test
    fun bySize_percentLockedScalesBothSides() {
        assertEquals(PixelSize(2000, 1500), targetSizeBySize(photo, SizeUnit.Percent, 50, 10, lockAspect = true))
    }

    @Test
    fun bySize_pixelsLockedKeepsAspect() {
        assertEquals(PixelSize(1600, 1200), targetSizeBySize(photo, SizeUnit.Pixels, 1600, 1, lockAspect = true))
        assertEquals(PixelSize(1600, 500), targetSizeBySize(photo, SizeUnit.Pixels, 1600, 500, lockAspect = false))
    }

    @Test
    fun bySize_hugeInputIsClamped() {
        val size = targetSizeBySize(photo, SizeUnit.Pixels, 90_000, 1, lockAspect = true)
        assertEquals(MaxOutputSide >= size.width, true)
        assertEquals(size.width.toLong() * size.height <= MaxOutputPixels, true)
    }

    @Test
    fun quickSize_putsTheLongerSideOnThePreset() {
        // Landscape: the width is the long edge, so it takes the preset itself.
        assertEquals(1920, widthForLongEdge(photo, 1920))
        // Portrait: the height is, so the width is the narrower side of that box.
        assertEquals(1440, widthForLongEdge(PixelSize(3000, 4000), 1920))
        // Either way the photo really comes out at the preset, which is what lights the chip.
        for (source in listOf(photo, PixelSize(3000, 4000))) {
            val target = targetSizeBySize(source, SizeUnit.Pixels, widthForLongEdge(source, 1080), 1, lockAspect = true)
            assertEquals(1080, maxOf(target.width, target.height))
        }
    }

    @Test
    fun split_partsTileExactly() {
        assertEquals(listOf(34, 33, 33), splitPartSizes(100, 3))
        val rects = splitRects(PixelSize(101, 50), 2, 2)
        assertEquals(4, rects.size)
        assertEquals(PixelSize(0, 0) to PixelSize(51, 25), rects[0])
        assertEquals(PixelSize(51, 25) to PixelSize(50, 25), rects[3])
    }

    @Test
    fun searchQuality_findsHighestThatFits() {
        // A fake encoder whose size grows with quality: q bytes * 10.
        val (q, bytes) = searchQuality(505, 10, 95) { ByteArray(it * 10) }!!
        assertEquals(50, q)
        assertEquals(500, bytes.size)
        assertNull(searchQuality(50, 10, 95) { ByteArray(it * 10) })
    }

    @Test
    fun outputFormat() {
        val all = PhotoFormat.entries
        assertEquals(PhotoFormat.Jpeg, outputFormatFor(PhotoFormat.Png, all, needsLossy = true))
        assertEquals(PhotoFormat.Png, outputFormatFor(PhotoFormat.Png, all, needsLossy = false))
        assertEquals(PhotoFormat.Jpeg, outputFormatFor(PhotoFormat.Heic, all - PhotoFormat.Heic, needsLossy = false))
        assertEquals(PhotoFormat.Heic, outputFormatFor(PhotoFormat.Heic, all, needsLossy = true))
    }

    @Test
    fun sniff() {
        assertEquals(PhotoFormat.Jpeg, sniffPhotoFormat(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0)))
        assertEquals(PhotoFormat.Heic, sniffPhotoFormat("\u0000\u0000\u0000\u0018ftypheic".encodeToByteArray()))
        assertEquals(PhotoFormat.Webp, sniffPhotoFormat("RIFF\u0000\u0000\u0000\u0000WEBPVP8 ".encodeToByteArray()))
    }

    @Test
    fun formatting() {
        assertEquals("4.8 MB", formatBytes((4.8 * 1024 * 1024).toLong()))
        assertEquals("312 KB", formatBytes(312L * 1024))
        assertEquals("−94%", formatSizeChange(1000, 60))
        assertEquals("+12%", formatSizeChange(100, 112))
    }
}
