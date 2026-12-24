package org.example.project.ui.crop

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CropGeometryTest {

    private fun assertNear(expected: Offset, actual: Offset, tolerance: Float = 0.01f) {
        assertTrue(abs(expected.x - actual.x) < tolerance && abs(expected.y - actual.y) < tolerance, "expected $expected, was $actual")
    }

    @Test
    fun viewAndImageSpace_roundTrip() {
        val p = Offset(30f, 170f)
        assertNear(p, viewToImage(imageToView(p, 400f, 200f, 33f), 400f, 200f, 33f))
    }

    @Test
    fun rotatedBounds_swapAtQuarterTurn() {
        val bounds = rotatedImageBounds(400f, 200f, 90f)
        assertEquals(200f, bounds.width, 0.01f)
        assertEquals(400f, bounds.height, 0.01f)
    }

    @Test
    fun fitRect_keepsAnUnrotatedRectInside() {
        val rect = Rect(-100f, -50f, 100f, 50f)
        assertEquals(rect, fitRectInsideImage(rect, 400f, 200f, 0f))
    }

    @Test
    fun fitRect_shrinksTheFullRectWhenRotated_keepingItsProportions() {
        val full = Rect(-200f, -100f, 200f, 100f)
        val fitted = fitRectInsideImage(full, 400f, 200f, 10f)
        assertTrue(fitted.width < full.width)
        assertEquals(2f, fitted.width / fitted.height, 0.001f)
        assertTrue(fitted.isInsideImage(400f, 200f, 10f))
        assertFalse(full.isInsideImage(400f, 200f, 10f))
    }

    @Test
    fun constrainedStep_slidesAlongTheAllowedAxis() {
        val result = constrainedStep(Offset.Zero, Offset(10f, 10f), step = { it }, valid = { it.x <= 0f })
        assertEquals(Offset(0f, 10f), result)
    }

    @Test
    fun perspectiveTransform_mapsCornersOntoTarget() {
        val from = listOf(Offset(10f, 20f), Offset(200f, 5f), Offset(220f, 180f), Offset(0f, 150f))
        val to = listOf(Offset(0f, 0f), Offset(100f, 0f), Offset(100f, 80f), Offset(0f, 80f))
        val matrix = perspectiveTransform(from, to)
        from.zip(to).forEach { (source, target) -> assertNear(target, matrix.map(source), 0.05f) }
    }

    @Test
    fun quadHitTest_prefersCornerThenEdgeThenInside() {
        val quad = listOf(Offset(0f, 0f), Offset(100f, 0f), Offset(100f, 100f), Offset(0f, 100f))
        val radii = QuadTouchRadii(strictCorner = 10f, corner = 20f, edge = 10f)
        assertEquals(QuadDragTarget.Corner(1), findQuadDragTarget(quad, Offset(98f, 3f), radii, overlayDraggable = true))
        assertEquals(QuadDragTarget.Edge(1, 2), findQuadDragTarget(quad, Offset(97f, 50f), radii, overlayDraggable = true))
        assertEquals(QuadDragTarget.Overlay, findQuadDragTarget(quad, Offset(50f, 50f), radii, overlayDraggable = true))
        assertEquals(null, findQuadDragTarget(quad, Offset(50f, 50f), radii, overlayDraggable = false))
    }

    @Test
    fun formatDegrees_oneDecimalAndNoNegativeZero() {
        assertEquals("0.0°", formatDegrees(-0.02f))
        assertEquals("-12.5°", formatDegrees(-12.5f))
        assertEquals("45.0°", formatDegrees(45f))
    }
}
