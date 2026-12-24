package org.example.project.ui.crop

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import org.example.project.ui.rotate.bakeQuarterTurnsAndFlip

/** The ruler's range: any angle, one full turn either way of straight. */
internal val CropRotationRange = -180f..180f

/**
 * One crop edit in progress: the bitmap being cropped, its rotation, the chosen ratio and either a
 * crop rectangle or four free corners.
 *
 * Geometry lives in the crop's view space (see CropGeometry.kt): bitmap pixel units around the
 * image's center, with the photo turned by [rotation] under a crop shape that stays square to the
 * screen. [crop] renders that into a new bitmap.
 *
 * It is a holder rather than `remember`ed locals so the two crop UIs — the full-screen [CropContent]
 * and the editor's [CropTool] — share one implementation of the edit, and [CropStage] can be
 * handed the whole of it.
 */
@Stable
internal class CropState(sourceImage: ImageBitmap?) {

    var image by mutableStateOf(sourceImage)
        private set

    var selectedOption by mutableStateOf(AspectRatioOptions.first())
        private set

    /** Fine rotation in clockwise degrees, within [CropRotationRange]. */
    var rotation by mutableFloatStateOf(0f)
        private set

    /** Bumped by [rotateQuarterTurn], so the stage can animate the quarter turn it just baked. */
    var quarterTurnCount by mutableIntStateOf(0)
        private set

    /** Each corner drags on its own (a perspective crop) instead of the crop being a rectangle. */
    var freeCorners by mutableStateOf(false)
        private set

    /** Dragging inside the crop moves the whole crop area. */
    var moveAreaEnabled by mutableStateOf(true)
        private set

    /** Crop points can't leave the photo. Off, they may go anywhere on the stage (outside is transparent). */
    var coerceToImage by mutableStateOf(true)
        private set

    /** A loupe follows the corner or edge being dragged. */
    var magnifierEnabled by mutableStateOf(true)
        private set

    /** The shape the rectangle crop is cut to; outside it the result is transparent. */
    var mask by mutableStateOf(RectCropMask)
        private set

    /** The rounded / cut-corner masks' radius, percent of the shorter side (0–50). */
    var maskCornerPercent by mutableIntStateOf(DefaultMaskCornerPercent)
        private set

    /** The last width:height typed for the custom ratio, kept while other ratios are picked. */
    var customRatioWidth by mutableFloatStateOf(1f)
        private set
    var customRatioHeight by mutableFloatStateOf(1f)
        private set

    var cropRect by mutableStateOf(sourceImage?.let { initialRect(it) } ?: Rect.Zero)
        private set

    /** Free corners, clockwise from top-left. */
    var points by mutableStateOf(cropRect.corners())
        private set

    // The shape the user last set. Rotating fits these into the turned photo rather than the
    // previous fit, so sweeping the ruler back and forth doesn't keep shrinking the crop.
    private var baseRect = cropRect
    private var basePoints = points

    /**
     * Where crop points may go when [coerceToImage] is off: the stage's visible area in view space,
     * which depends on layout, so the stage reports it (it isn't snapshot state on purpose).
     */
    private var looseBounds: Rect? = null

    val canCrop: Boolean
        get() = image != null && if (freeCorners) points.isUsableQuad() else cropRect.width >= 1f && cropRect.height >= 1f

    private val imageWidth get() = image?.width?.toFloat() ?: 0f
    private val imageHeight get() = image?.height?.toFloat() ?: 0f

    /** Where the rect and points may go right now, with the coerce option off. */
    fun freeBounds(): Rect = looseBounds ?: rotatedImageBounds(imageWidth, imageHeight, rotation)

    fun isRectAllowed(rect: Rect): Boolean =
        if (coerceToImage) rect.isInsideImage(imageWidth, imageHeight, rotation) else rect.isInside(freeBounds())

    fun isPointAllowed(point: Offset): Boolean =
        if (coerceToImage) isInsideImage(point, imageWidth, imageHeight, rotation) else freeBounds().contains(point)

    fun constrainPoint(point: Offset): Offset =
        if (coerceToImage) clampPointToImage(point, imageWidth, imageHeight, rotation) else point.coerceIn(freeBounds())

    private fun constrainRect(rect: Rect): Rect =
        if (coerceToImage) fitRectInsideImage(rect, imageWidth, imageHeight, rotation) else rect.intersectOrSelf(freeBounds())

    /** Picks a ratio chip. A fixed ratio re-centers the rect; free-form keeps it where it is. */
    fun selectOption(option: AspectRatioOption) {
        if (freeCorners) changeFreeCorners(false)
        selectedOption = option
        val image = image ?: return
        if (option.ratio != null) setRect(constrainRect(ratioRect(image, option.ratio)))
    }

    /** Picks the custom ratio chip, with the last width:height typed for it. */
    fun selectCustomRatio() = selectOption(customAspectRatioOption(customRatioWidth, customRatioHeight))

    /** A new custom width:height; ignored unless both are positive. */
    fun updateCustomRatio(width: Float, height: Float) {
        if (!(width > 0f && height > 0f) || width.isInfinite() || height.isInfinite()) return
        customRatioWidth = width
        customRatioHeight = height
        selectCustomRatio()
    }

    /** Picks a crop mask. Masks cut the rectangle crop, so this leaves free corners. */
    fun selectMask(newMask: CropMask) {
        if (freeCorners) changeFreeCorners(false)
        if (newMask.id != mask.id) maskCornerPercent = DefaultMaskCornerPercent
        mask = newMask
    }

    fun updateMaskCornerPercent(percent: Int) {
        maskCornerPercent = percent.coerceIn(0, 50)
    }

    /** The mask's shape as it will be cut, the corner radius applied. */
    val maskShape get() = mask.shapeFor(maskCornerPercent)

    fun updateCropRect(rect: Rect) = setRect(rect)

    fun updatePoints(newPoints: List<Offset>) {
        points = newPoints
        basePoints = newPoints
    }

    private fun setRect(rect: Rect) {
        cropRect = rect
        baseRect = rect
    }

    fun updateRotation(degrees: Float) {
        rotation = degrees.coerceIn(CropRotationRange)
        cropRect = constrainRect(baseRect)
        points = basePoints.map(::constrainPoint)
    }

    fun changeFreeCorners(enabled: Boolean) {
        if (enabled == freeCorners) return
        if (enabled) {
            updatePoints(cropRect.corners())
        } else {
            selectedOption = AspectRatioOptions.first()
            setRect(constrainRect(points.boundingRect()))
        }
        freeCorners = enabled
    }

    fun changeMoveArea(enabled: Boolean) {
        moveAreaEnabled = enabled
    }

    fun changeMagnifier(enabled: Boolean) {
        magnifierEnabled = enabled
    }

    fun changeCoerceToImage(enabled: Boolean) {
        coerceToImage = enabled
        if (enabled) {
            setRect(constrainRect(cropRect))
            updatePoints(points.map(::constrainPoint))
        }
    }

    /** Called by the stage on layout; with the coerce option off the crop must stay on screen. */
    fun onLooseBoundsChanged(bounds: Rect) {
        if (bounds == looseBounds) return
        looseBounds = bounds
        if (!coerceToImage) {
            cropRect = cropRect.intersectOrSelf(bounds)
            points = points.map { it.coerceIn(bounds) }
        }
    }

    /** The ruler's rotate button: a quarter turn clockwise, baked into the bitmap. */
    fun rotateQuarterTurn() {
        transform(1, flipHorizontal = false, flipVertical = false)
        quarterTurnCount++
    }

    /**
     * Rotates/flips the working bitmap itself (these are exact pixel moves). The crop is re-seeded
     * for the new bitmap, keeping the chosen ratio and the fine rotation.
     */
    fun transform(quarterTurns: Int, flipHorizontal: Boolean, flipVertical: Boolean) {
        val transformed = bakeQuarterTurnsAndFlip(image ?: return, quarterTurns, flipHorizontal, flipVertical)
        image = transformed
        val seed = selectedOption.ratio?.let { ratioRect(transformed, it) } ?: initialRect(transformed)
        setRect(constrainRect(seed))
        updatePoints(cropRect.corners())
    }

    /** The cropped bitmap, or `null` when there is nothing to crop. */
    fun crop(): ImageBitmap? {
        val image = image ?: return null
        if (!canCrop) return null
        if (freeCorners) return renderQuadCrop(image, rotation, points)
        val cropped = renderRectCrop(image, rotation, cropRect)
        return if (mask.isRectangle) cropped else applyCropMask(cropped, maskShape)
    }

    private companion object {
        fun initialRect(image: ImageBitmap): Rect =
            Rect(-image.width / 2f, -image.height / 2f, image.width / 2f, image.height / 2f)

        fun ratioRect(image: ImageBitmap, ratio: Float): Rect = centeredRectForRatio(initialRect(image), ratio)
    }
}

private fun Rect.intersectOrSelf(bounds: Rect): Rect {
    val clipped = intersect(bounds)
    return if (clipped.width >= 1f && clipped.height >= 1f) clipped else this
}
