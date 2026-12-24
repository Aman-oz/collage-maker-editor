package org.example.project.ui.phototools

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * One file a tool made: its encoded bytes, size and format, and [pixels], the picture that was
 * encoded (after any palette reduction), shown when the file itself can't be decoded here (QOI,
 * TIFF on Android, …) or is lossless anyway.
 */
internal class PhotoPiece(val bytes: ByteArray, val width: Int, val height: Int, val format: PhotoFormat, val pixels: ImageBitmap)

/** A picked photo, read and decoded: the original file's bytes, its format and the upright picture. */
internal class SourcePhoto(val bytes: ByteArray, val format: PhotoFormat?, val image: ImageBitmap) {
    val size: PixelSize get() = PixelSize(image.width, image.height)
}

/**
 * Runs [tool] with [settings] over [source]. Every tool but Split makes one file; Split makes one
 * per cell, row by row. Suspends only to stay cancellable between encodes (a newer setting
 * cancels the preview that is still working on an older one).
 */
internal suspend fun runPhotoTool(tool: PhotoTool, settings: PhotoToolSettings, source: SourcePhoto): List<PhotoPiece> {
    val writable = writablePhotoFormats
    return when (tool) {
        PhotoTool.Resize, PhotoTool.Compress -> {
            // Both tools resize into a box: Resize into the typed width and height, Compress into
            // its size slider's percentage. Only Compress trades detail for bytes, so only it
            // needs a format with a quality setting — a PNG it compresses is written as JPEG.
            val format = if (settings.telegram) {
                PhotoFormat.Png // Telegram's preset is always a lossless PNG, as in ImageToolbox.
            } else {
                outputFormatFor(source.format, writable, needsLossy = tool == PhotoTool.Compress)
            }
            var spec = settings.resizeSpec
            var target = settings.bySizeTarget(source.size)
            if (spec.type == ResizeType.Flexible) {
                target = settings.bySizeResult(source.size)
                spec = ResizeSpec(ResizeType.Explicit, spec.anchor, spec.scaleMode, spec.colorSpace, spec.canvasColor, spec.blurRadius, spec.position, spec.upscaleToFit)
            }
            listOf(encodePiece(resizeBy(source.image, target, spec), format, settings.quality, settings.trueLossless))
        }
        PhotoTool.Convert -> {
            val format = settings.format.takeIf { it in writable } ?: PhotoFormat.Jpeg
            listOf(encodePiece(source.image, format, settings.quality, settings.trueLossless))
        }
        PhotoTool.Split -> if (settings.split == SplitMode.Cut) {
            val format = cutOutputFormat(settings, source.format, writable)
            val cut = cutAndMerge(source.image, cutPlan(source.size, settings))
            listOf(encodePiece(cut, format, settings.quality, settings.trueLossless))
        } else {
            val format = outputFormatFor(source.format, writable, needsLossy = false)
            splitRects(source.size, settings.splitColumns, settings.splitRows).map { (offset, size) ->
                currentCoroutineContext().ensureActive()
                encodePiece(cropImage(source.image, offset, size), format, SplitQuality)
            }
        }
    }
}

/** Split keeps the pieces close to the original: they are meant to be posted as they are. */
private const val SplitQuality = 95

private fun encodePiece(image: ImageBitmap, format: PhotoFormat, quality: Int, lossless: Boolean = false): PhotoPiece {
    // JPEG, HEIC, BMP and JPEG 2000 are written without alpha: transparent pixels would turn black, so they go on white first.
    val flat = if (format.hasAlpha) image else onWhite(image)
    val q = quality.coerceIn(format.qualityRange)
    val bytes = encodePhoto(flat, format, q, lossless && format == PhotoFormat.Webp && canWriteLosslessWebp)
    return PhotoPiece(bytes, image.width, image.height, format, flat)
}

private fun onWhite(image: ImageBitmap): ImageBitmap {
    val out = ImageBitmap(image.width, image.height)
    val canvas = Canvas(out)
    canvas.drawRect(0f, 0f, image.width.toFloat(), image.height.toFloat(), Paint().apply { color = Color.White })
    canvas.drawImage(image, androidx.compose.ui.geometry.Offset.Zero, Paint())
    return out
}

/**
 * Scales [source] to [size]. A big reduction goes in halving steps first: one bilinear draw from
 * a 4000 px photo to 400 px samples only a few source pixels per output pixel and aliases badly.
 */
internal fun scaleImage(source: ImageBitmap, size: PixelSize): ImageBitmap {
    if (size.width == source.width && size.height == source.height) return source
    var current = source
    while (current.width / 2 >= size.width && current.height / 2 >= size.height) {
        current = draw(current, PixelSize(current.width / 2, current.height / 2))
    }
    return draw(current, size)
}

private fun draw(source: ImageBitmap, size: PixelSize): ImageBitmap {
    val out = ImageBitmap(size.width, size.height)
    Canvas(out).drawImageRect(
        image = source,
        srcOffset = IntOffset.Zero,
        srcSize = IntSize(source.width, source.height),
        dstOffset = IntOffset.Zero,
        dstSize = IntSize(size.width, size.height),
        paint = Paint().apply { filterQuality = FilterQuality.High },
    )
    return out
}

/** The [size] region of [source] at [offset], pixel for pixel. */
internal fun cropImage(source: ImageBitmap, offset: PixelSize, size: PixelSize): ImageBitmap {
    val out = ImageBitmap(size.width, size.height)
    Canvas(out).drawImageRect(
        image = source,
        srcOffset = IntOffset(offset.width, offset.height),
        srcSize = IntSize(size.width, size.height),
        dstOffset = IntOffset.Zero,
        dstSize = IntSize(size.width, size.height),
        paint = Paint(),
    )
    return out
}
