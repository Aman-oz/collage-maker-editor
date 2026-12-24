package org.example.project.ui.phototools

import androidx.compose.ui.graphics.ImageBitmap

/**
 * The file formats the Photo Tools read and write, ImageToolbox's list. [hasQuality] formats take
 * the quality slider ([qualityRange]); [lossy] ones can trade quality for bytes, so a file-size
 * target can use them. Formats without [hasAlpha] are put on white first. New formats go at the
 * end: the saved settings keep a format as its ordinal.
 */
enum class PhotoFormat(
    val label: String,
    val extension: String,
    val mimeType: String,
    val lossy: Boolean,
    val hasAlpha: Boolean,
    val hasQuality: Boolean = lossy,
    val qualityRange: IntRange = 1..100,
) {
    Jpeg("JPG", "jpg", "image/jpeg", lossy = true, hasAlpha = false),
    Png("PNG", "png", "image/png", lossy = false, hasAlpha = true),
    Webp("WEBP", "webp", "image/webp", lossy = true, hasAlpha = true),
    Heic("HEIC", "heic", "image/heic", lossy = true, hasAlpha = false),
    Avif("AVIF", "avif", "image/avif", lossy = true, hasAlpha = true),
    Jxl("JXL", "jxl", "image/jxl", lossy = true, hasAlpha = true),
    Bmp("BMP", "bmp", "image/bmp", lossy = false, hasAlpha = false),
    // ImageToolbox's JPEG 2000 quality starts at 20.
    Jpeg2000("JPEG 2000", "jp2", "image/jp2", lossy = true, hasAlpha = false, qualityRange = 20..100),
    Tiff("TIFF", "tiff", "image/tiff", lossy = false, hasAlpha = true),
    Qoi("QOI", "qoi", "image/qoi", lossy = false, hasAlpha = true),
    Ico("ICO", "ico", "image/x-icon", lossy = false, hasAlpha = true),
    // GIF's quality is its palette size (2–256 colours); not a byte target, so not [lossy].
    Gif("GIF", "gif", "image/gif", lossy = false, hasAlpha = true, hasQuality = true),
}

/** Convert's formats, in ImageToolbox's order. */
val ConvertFormats: List<PhotoFormat> = listOf(PhotoFormat.Jpeg, PhotoFormat.Png, PhotoFormat.Webp, PhotoFormat.Avif, PhotoFormat.Heic, PhotoFormat.Jxl, PhotoFormat.Bmp, PhotoFormat.Jpeg2000, PhotoFormat.Tiff, PhotoFormat.Qoi, PhotoFormat.Ico, PhotoFormat.Gif)

/** A photo decoded for the Photo Tools, upright (EXIF orientation applied). */
internal class DecodedPhoto(val image: ImageBitmap, val format: PhotoFormat?)

/**
 * The formats this device can write. BMP, QOI, ICO, GIF and TIFF always can (plain Kotlin where
 * the system has no encoder); HEIC, AVIF, JPEG 2000 and JXL only where the system encodes them
 * (iOS ImageIO, checked at run time; Android has none of them without a native library).
 */
internal expect val writablePhotoFormats: List<PhotoFormat>

/**
 * The formats the photo library takes as they are. Anything else (QOI, ICO, …) is saved to a
 * file the user picks instead.
 */
internal expect val galleryPhotoFormats: Set<PhotoFormat>

/**
 * Decodes [bytes] upright, at full size or, with [maxSide], shrunk so its longer side is at most
 * that (a preview). Platform code rather than `decodeImageBitmap`: Skia on iOS can't read HEIC
 * and neither platform's plain decoder applies the EXIF orientation a camera original carries.
 */
internal expect fun decodePhoto(bytes: ByteArray, maxSide: Int? = null): ImageBitmap

/**
 * Encodes [image] as [format] at [quality] (1–100; PNG ignores it). The image is opaque for JPEG/HEIC.
 * [lossless] (WEBP only, where [canWriteLosslessWebp]) writes lossless WEBP and ignores [quality].
 */
internal expect fun encodePhoto(image: ImageBitmap, format: PhotoFormat, quality: Int, lossless: Boolean = false): ByteArray

/**
 * Whether this device can write lossless WEBP: always on iOS (Skia), on Android from 10 (API 29),
 * where `Bitmap.compress` writes lossless WEBP; older Android only writes lossy WEBP.
 */
internal expect val canWriteLosslessWebp: Boolean

/** Wraps packed, unpremultiplied `0xAARRGGBB` [pixels] (as `readPixels` gives them) in a new bitmap. */
internal expect fun argbToImageBitmap(pixels: IntArray, width: Int, height: Int): ImageBitmap

/**
 * Saves already-encoded [bytes] to the photo library as they are. FileKit's `saveImageToGallery`
 * re-encodes through `UIImage` on iOS, which would undo the format and size the tool just chose.
 */
internal expect suspend fun saveEncodedPhotoToGallery(bytes: ByteArray, filename: String)

/** Guesses a file's format from its first bytes; `null` for anything else. */
internal fun sniffPhotoFormat(bytes: ByteArray): PhotoFormat? {
    fun at(i: Int) = if (i < bytes.size) bytes[i].toInt() and 0xFF else -1
    fun ascii(from: Int, text: String) = text.indices.all { at(from + it) == text[it].code }
    return when {
        at(0) == 0xFF && at(1) == 0xD8 -> PhotoFormat.Jpeg
        at(0) == 0x89 && ascii(1, "PNG") -> PhotoFormat.Png
        ascii(0, "RIFF") && ascii(8, "WEBP") -> PhotoFormat.Webp
        ascii(4, "ftyp") && listOf("avif", "avis").any { ascii(8, it) } -> PhotoFormat.Avif
        ascii(4, "ftyp") && listOf("heic", "heix", "hevc", "heim", "heis", "mif1", "msf1").any { ascii(8, it) } -> PhotoFormat.Heic
        at(0) == 0xFF && at(1) == 0x0A -> PhotoFormat.Jxl
        ascii(4, "JXL ") -> PhotoFormat.Jxl
        ascii(4, "jP  ") || (at(0) == 0xFF && at(1) == 0x4F && at(2) == 0xFF && at(3) == 0x51) -> PhotoFormat.Jpeg2000
        ascii(0, "GIF8") -> PhotoFormat.Gif
        ascii(0, "BM") -> PhotoFormat.Bmp
        ascii(0, "II*") || ascii(0, "MM") && at(3) == 42 -> PhotoFormat.Tiff
        ascii(0, "qoif") -> PhotoFormat.Qoi
        at(0) == 0 && at(1) == 0 && at(2) == 1 && at(3) == 0 -> PhotoFormat.Ico
        else -> null
    }
}
