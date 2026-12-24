package org.example.project.ui.phototools

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.saveImageToGallery
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

/**
 * Bitmap.compress writes JPEG, PNG and WEBP; BMP, TIFF, QOI, ICO and GIF are written in Kotlin.
 * HEIC, AVIF, JXL and JPEG 2000 need native encoders (ImageToolbox bundles avif-coder, jxl-coder
 * and a JP2 encoder for them), which this app doesn't ship, so they aren't offered.
 */
internal actual val writablePhotoFormats: List<PhotoFormat> = listOf(PhotoFormat.Jpeg, PhotoFormat.Png, PhotoFormat.Webp, PhotoFormat.Bmp, PhotoFormat.Tiff, PhotoFormat.Qoi, PhotoFormat.Ico, PhotoFormat.Gif)

// MediaStore takes these as images; TIFF, QOI and ICO go to a file the user picks.
internal actual val galleryPhotoFormats: Set<PhotoFormat> = setOf(PhotoFormat.Jpeg, PhotoFormat.Png, PhotoFormat.Webp, PhotoFormat.Heic, PhotoFormat.Avif, PhotoFormat.Gif, PhotoFormat.Bmp)

internal actual fun zlibDeflate(data: ByteArray, level: Int): ByteArray {
    val deflater = java.util.zip.Deflater(level.coerceIn(0, 9))
    try {
        deflater.setInput(data)
        deflater.finish()
        val out = ByteArrayOutputStream(data.size / 2 + 64)
        val buffer = ByteArray(64 * 1024)
        while (!deflater.finished()) {
            val n = deflater.deflate(buffer)
            out.write(buffer, 0, n)
        }
        return out.toByteArray()
    } finally {
        deflater.end()
    }
}

internal actual fun decodePhoto(bytes: ByteArray, maxSide: Int?): ImageBitmap {
    val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }
    if (maxSide != null) {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
        options.inSampleSize = sample
    }
    val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        ?: error("Could not decode image (${bytes.size} bytes)")
    val upright = applyExifOrientation(decoded, bytes)
    val scaled = if (maxSide != null && maxOf(upright.width, upright.height) > maxSide) {
        val f = maxSide.toFloat() / maxOf(upright.width, upright.height)
        Bitmap.createScaledBitmap(upright, (upright.width * f).toInt().coerceAtLeast(1), (upright.height * f).toInt().coerceAtLeast(1), true)
    } else {
        upright
    }
    return scaled.asImageBitmap()
}

/** BitmapFactory ignores the EXIF orientation tag, so a portrait camera JPEG would come out on its side. */
private fun applyExifOrientation(bitmap: Bitmap, bytes: ByteArray): Bitmap {
    val orientation = runCatching {
        ExifInterface(ByteArrayInputStream(bytes)).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
    val matrix = Matrix()
    when (orientation) {
        ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.postRotate(90f); matrix.postScale(-1f, 1f) }
        ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.postRotate(270f); matrix.postScale(-1f, 1f) }
        else -> return bitmap
    }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}

internal actual val canWriteLosslessWebp: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

internal actual fun argbToImageBitmap(pixels: IntArray, width: Int, height: Int): ImageBitmap =
    Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()

internal actual fun encodePhoto(image: ImageBitmap, format: PhotoFormat, quality: Int, lossless: Boolean): ByteArray {
    encodeInKotlin(image, format, quality)?.let { return it }
    val webpLossless = lossless && format == PhotoFormat.Webp && canWriteLosslessWebp
    val compressFormat = when (format) {
        PhotoFormat.Jpeg -> Bitmap.CompressFormat.JPEG
        PhotoFormat.Png -> Bitmap.CompressFormat.PNG
        PhotoFormat.Webp -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (webpLossless) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            // Android 10: the old WEBP format writes lossless at quality 100.
            @Suppress("DEPRECATION")
            Bitmap.CompressFormat.WEBP
        }
        else -> error("${format.label} can't be written on Android")
    }
    var bitmap = image.asAndroidBitmap()
    if (bitmap.config == Bitmap.Config.HARDWARE) bitmap = bitmap.copy(Bitmap.Config.ARGB_8888, false)
    val out = ByteArrayOutputStream()
    val q = if (webpLossless) 100 else quality.coerceIn(1, 100)
    check(bitmap.compress(compressFormat, q, out)) { "Could not encode ${format.label}" }
    return out.toByteArray()
}

// FileKit writes the bytes as they are into MediaStore, which takes the type from the file name.
internal actual suspend fun saveEncodedPhotoToGallery(bytes: ByteArray, filename: String) {
    FileKit.saveImageToGallery(bytes, filename).getOrThrow()
}
