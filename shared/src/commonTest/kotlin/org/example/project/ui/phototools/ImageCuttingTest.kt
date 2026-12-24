package org.example.project.ui.phototools

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ImageCuttingTest {

    private val photo = PixelSize(200, 100)

    private fun cut(
        v: Pair<Float, Float> = 0f to 1f,
        h: Pair<Float, Float> = 0f to 1f,
    ) = PhotoToolSettings(
        splitMode = SplitMode.Cut.ordinal,
        cutVerticalStart = v.first,
        cutVerticalEnd = v.second,
        cutHorizontalStart = h.first,
        cutHorizontalEnd = h.second,
    )

    @Test
    fun theWholeSideOrAnEmptyRangeIsNoCut() {
        assertNull(cutBounds(0f, 1f, 200))
        // Rounds out to the whole side.
        assertNull(cutBounds(0.001f, 0.999f, 200))
        // Start and end meet.
        assertNull(cutBounds(0.5f, 0.5f, 200))
        assertEquals(50 to 150, cutBounds(0.25f, 0.75f, 200))
    }

    @Test
    fun aCutJoinsThePartsAroundIt() {
        val plan = cutPlan(photo, cut(v = 0.25f to 0.75f))
        assertEquals(listOf(Span(0, 50), Span(150, 50)), plan.columns)
        assertEquals(listOf(Span(0, 100)), plan.rows)
        assertEquals(PixelSize(100, 100), PixelSize(plan.width, plan.height))
    }

    @Test
    fun aHorizontalCutJoinsTheRowsAroundIt() {
        val plan = cutPlan(photo, cut(h = 0.2f to 0.6f))
        assertEquals(listOf(Span(0, 200)), plan.columns)
        assertEquals(listOf(Span(0, 20), Span(60, 40)), plan.rows)
    }

    @Test
    fun aCutFromAnEdgeKeepsOnlyTheOtherSide() {
        assertEquals(listOf(Span(120, 80)), cutPlan(photo, cut(v = 0f to 0.6f)).columns)
        assertEquals(listOf(Span(0, 40)), cutPlan(photo, cut(h = 0.4f to 1f)).rows)
    }

    @Test
    fun bothCutsMakeAGridOfCells() {
        val plan = cutPlan(photo, cut(v = 0.25f to 0.75f, h = 0.4f to 0.6f))
        assertEquals(2, plan.columns.size)
        assertEquals(2, plan.rows.size)
        assertEquals(PixelSize(100, 80), PixelSize(plan.width, plan.height))
    }

    @Test
    fun thePreviewShowsTheSameAreasAsTheCut() {
        assertNull(cutPreviewRects(cut()))
        // Two cuts keep the four corners, each a cell the cut then joins.
        val rects = cutPreviewRects(cut(v = 0.25f to 0.75f, h = 0.2f to 0.6f))!!
        assertEquals(4, rects.size)
        assertContentEquals(floatArrayOf(0f, 0f, 0.25f, 0.2f), rects[0])
        assertContentEquals(floatArrayOf(0f, 0.6f, 0.25f, 1f), rects[1])
        assertContentEquals(floatArrayOf(0.75f, 0f, 1f, 0.2f), rects[2])
        assertContentEquals(floatArrayOf(0.75f, 0.6f, 1f, 1f), rects[3])
    }

    @Test
    fun aCutIsSavedInThePickedFormatOrThePhotosOwn() {
        val writable = listOf(PhotoFormat.Jpeg, PhotoFormat.Png, PhotoFormat.Webp)
        assertEquals(PhotoFormat.Png, cutOutputFormat(PhotoToolSettings(), PhotoFormat.Png, writable))
        assertEquals(PhotoFormat.Webp, cutOutputFormat(PhotoToolSettings(cutFormat = PhotoFormat.Webp.ordinal), PhotoFormat.Png, writable))
        // Picked, but not writable here: the photo's own format.
        assertEquals(PhotoFormat.Png, cutOutputFormat(PhotoToolSettings(cutFormat = PhotoFormat.Jxl.ordinal), PhotoFormat.Png, writable))
    }
}
