package org.example.project.ui.phototools

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ResizeTypesTest {
    private val landscape = PixelSize(4000, 3000)
    private val portrait = PixelSize(3000, 4000)

    @Test
    fun flexibleFollowsTheAnchor() {
        assertEquals(PixelSize(800, 600), flexibleSize(landscape, 800, 800, ResizeAnchor.Default))
        assertEquals(PixelSize(600, 800), flexibleSize(portrait, 800, 500, ResizeAnchor.Default))
        assertEquals(PixelSize(1000, 750), flexibleSize(landscape, 1000, 300, ResizeAnchor.Width))
        assertEquals(PixelSize(400, 300), flexibleSize(landscape, 1000, 300, ResizeAnchor.Height))
        assertEquals(PixelSize(1000, 750), flexibleSize(landscape, 1000, 300, ResizeAnchor.Max))
        assertEquals(PixelSize(400, 300), flexibleSize(landscape, 1000, 300, ResizeAnchor.Min))
    }

    @Test
    fun aspectPresetCropsOrGrows() {
        // 1:1 on a 4:3 photo: cropped to the short side, or grown to the long side when fitted.
        assertEquals(PixelSize(3000, 3000), aspectPresetSize(landscape, 1f, fit = false))
        assertEquals(PixelSize(4000, 4000), aspectPresetSize(landscape, 1f, fit = true))
        assertEquals(PixelSize(3000, 5333), aspectPresetSize(portrait, 9f / 16, fit = true))
    }

    @Test
    fun fitAndCropDrawSizes() {
        assertEquals(PixelSize(1000, 750), fitInsideSize(landscape, PixelSize(1000, 1000)))
        assertEquals(landscape, cropDrawSize(landscape, PixelSize(1000, 1000), upscale = true))
        assertEquals(PixelSize(5333, 4000), cropDrawSize(landscape, PixelSize(2000, 4000), upscale = true))
        assertEquals(landscape, cropDrawSize(landscape, PixelSize(2000, 4000), upscale = false))
    }

    @Test
    fun presetsSetTheTarget() {
        val telegram = PhotoToolSettings(telegram = true)
        assertEquals(PixelSize(512, 384), telegram.bySizeResult(landscape))
        val square = PhotoToolSettings(aspectRatio = 1f)
        assertEquals(PixelSize(3000, 3000), square.bySizeTarget(landscape))
    }

    @Test
    fun everyKernelPeaksAtItsCentre() {
        for (mode in ScaleMode.entries) {
            val k = mode.kernel ?: continue
            val centre = k.weight(0.0)
            assertTrue(centre > 0.0, "$mode at 0 is $centre")
            for (i in 1..20) {
                val x = k.support * i / 20
                assertTrue(abs(k.weight(x)) <= centre + 1e-9, "$mode at $x exceeds its centre")
            }
        }
    }
}
