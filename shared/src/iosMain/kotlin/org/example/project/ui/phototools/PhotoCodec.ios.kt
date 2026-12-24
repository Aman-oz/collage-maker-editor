@file:OptIn(ExperimentalForeignApi::class, kotlinx.cinterop.BetaInteropApi::class)
@file:Suppress("UNCHECKED_CAST")

package org.example.project.ui.phototools

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.convert
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import kotlinx.cinterop.DoubleVar
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.ULongVar
import kotlinx.cinterop.reinterpret
import platform.zlib.Z_OK
import platform.zlib.compress2
import platform.zlib.compressBound
import kotlinx.coroutines.suspendCancellableCoroutine
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import platform.CoreFoundation.CFDataRef
import platform.CoreFoundation.CFDictionaryCreateMutable
import platform.CoreFoundation.CFDictionarySetValue
import platform.CoreFoundation.CFMutableDataRef
import platform.CoreFoundation.CFMutableDictionaryRef
import platform.CoreFoundation.CFNumberCreate
import platform.CoreFoundation.CFRelease
import platform.CoreFoundation.CFStringCreateWithCString
import platform.CoreFoundation.kCFBooleanTrue
import platform.CoreFoundation.kCFNumberDoubleType
import platform.CoreFoundation.kCFNumberIntType
import platform.CoreFoundation.kCFStringEncodingUTF8
import platform.CoreFoundation.kCFTypeDictionaryKeyCallBacks
import platform.CoreFoundation.kCFTypeDictionaryValueCallBacks
import platform.CoreGraphics.CGBitmapContextCreate
import platform.CoreGraphics.CGBitmapContextCreateImage
import platform.CoreGraphics.CGColorSpaceCreateWithName
import platform.CoreGraphics.CGColorSpaceRelease
import platform.CoreGraphics.CGContextDrawImage
import platform.CoreGraphics.CGContextRelease
import platform.CoreGraphics.CGImageAlphaInfo
import platform.CoreGraphics.CGImageGetHeight
import platform.CoreGraphics.CGImageGetWidth
import platform.CoreGraphics.CGImageRef
import platform.CoreGraphics.CGImageRelease
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.kCGBitmapByteOrder32Big
import platform.CoreGraphics.kCGColorSpaceSRGB
import platform.Foundation.CFBridgingRelease
import platform.Foundation.CFBridgingRetain
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSMutableData
import platform.Foundation.create
import platform.ImageIO.CGImageDestinationAddImage
import platform.ImageIO.CGImageDestinationCopyTypeIdentifiers
import platform.ImageIO.CGImageSourceCopyTypeIdentifiers
import platform.ImageIO.kCGImagePropertyTIFFCompression
import platform.ImageIO.kCGImagePropertyTIFFDictionary
import platform.ImageIO.CGImageDestinationCreateWithData
import platform.ImageIO.CGImageDestinationFinalize
import platform.ImageIO.CGImageSourceCreateImageAtIndex
import platform.ImageIO.CGImageSourceCreateThumbnailAtIndex
import platform.ImageIO.CGImageSourceCreateWithData
import platform.ImageIO.kCGImageDestinationLossyCompressionQuality
import platform.ImageIO.kCGImageSourceCreateThumbnailFromImageAlways
import platform.ImageIO.kCGImageSourceCreateThumbnailWithTransform
import platform.ImageIO.kCGImageSourceThumbnailMaxPixelSize
import platform.Photos.PHAssetCreationRequest
import platform.Photos.PHAssetResourceCreationOptions
import platform.Photos.PHAssetResourceTypePhoto
import platform.Photos.PHPhotoLibrary
import platform.posix.memcpy
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** ImageIO's type identifier for each format it may write or read. */
private val ImageIoTypes: Map<PhotoFormat, String> = mapOf(
        PhotoFormat.Jpeg to "public.jpeg", PhotoFormat.Png to "public.png", PhotoFormat.Webp to "org.webmproject.webp", PhotoFormat.Heic to "public.heic",
        PhotoFormat.Avif to "public.avif", PhotoFormat.Jxl to "public.jpeg-xl", PhotoFormat.Bmp to "com.microsoft.bmp", PhotoFormat.Jpeg2000 to "public.jpeg-2000",
        PhotoFormat.Tiff to "public.tiff", PhotoFormat.Gif to "com.compuserve.gif", PhotoFormat.Ico to "com.microsoft.ico",
    )

private fun cfStrings(array: Any?): Set<String> = (array as? List<*>)?.filterIsInstance<String>()?.toSet() ?: emptySet()

/** The types this device's ImageIO can write: AVIF, JPEG 2000 and JXL depend on the iOS version. */
private val imageIoWritable: Set<String> by lazy { cfStrings(CFBridgingRelease(CGImageDestinationCopyTypeIdentifiers())) }
private val imageIoReadable: Set<String> by lazy { cfStrings(CFBridgingRelease(CGImageSourceCopyTypeIdentifiers())) }

/** Written by ImageIO when this device has the encoder; nothing else can write them here. */
private val SystemOnly = setOf(PhotoFormat.Heic, PhotoFormat.Avif, PhotoFormat.Jxl, PhotoFormat.Jpeg2000)

internal actual val writablePhotoFormats: List<PhotoFormat> by lazy {
    PhotoFormat.entries.filter { it !in SystemOnly || ImageIoTypes[it] in imageIoWritable }
}

// Photos keeps what ImageIO can show; QOI and ICO (an icon set, not a photo) are saved to Files.
internal actual val galleryPhotoFormats: Set<PhotoFormat> by lazy {
    PhotoFormat.entries.filter { it != PhotoFormat.Ico && ImageIoTypes[it] in imageIoReadable }.toSet()
}

internal actual fun zlibDeflate(data: ByteArray, level: Int): ByteArray {
    if (data.isEmpty()) return byteArrayOf(0x78, 0x01, 0x03, 0x00, 0x00, 0x00, 0x00, 0x01)
    val bound = compressBound(data.size.convert())
    val out = ByteArray(bound.toInt())
    val written = memScoped {
        val length = alloc<ULongVar>().apply { value = bound }
        val rc = data.usePinned { src ->
            out.usePinned { dst ->
                compress2(dst.addressOf(0).reinterpret(), length.ptr, src.addressOf(0).reinterpret(), data.size.convert(), level.coerceIn(0, 9))
            }
        }
        check(rc == Z_OK) { "Could not compress ($rc)" }
        length.value.toInt()
    }
    return out.copyOf(written)
}

private fun ByteArray.toNSData(): NSData = usePinned { NSData.create(bytes = it.addressOf(0), length = size.convert()) }

private fun NSData.toByteArray(): ByteArray {
    val out = ByteArray(length.toInt())
    if (out.isNotEmpty()) out.usePinned { memcpy(it.addressOf(0), bytes, length) }
    return out
}

/**
 * ImageIO reads every format the Photos library holds (HEIC included) and, through the thumbnail
 * call with `WithTransform`, hands back the picture already turned upright. Asked for a "thumbnail"
 * as large as the photo itself, that is simply the full-size, upright photo.
 */
internal actual fun decodePhoto(bytes: ByteArray, maxSide: Int?): ImageBitmap {
    val data = CFBridgingRetain(bytes.toNSData()) as CFDataRef
    val source = CGImageSourceCreateWithData(data, null) ?: run { CFRelease(data); error("Could not read image") }
    try {
        val raw = CGImageSourceCreateImageAtIndex(source, 0u, null) ?: error("Could not decode image")
        val fullSide = maxOf(CGImageGetWidth(raw), CGImageGetHeight(raw)).toInt()
        CGImageRelease(raw)
        val side = if (maxSide != null) minOf(maxSide, fullSide) else fullSide
        val options = cfDictionary { dict ->
            CFDictionarySetValue(dict, kCGImageSourceCreateThumbnailFromImageAlways, kCFBooleanTrue)
            CFDictionarySetValue(dict, kCGImageSourceCreateThumbnailWithTransform, kCFBooleanTrue)
            val number = memScoped {
                val v = alloc<IntVar>().apply { value = side }
                CFNumberCreate(null, kCFNumberIntType, v.ptr)
            }
            CFDictionarySetValue(dict, kCGImageSourceThumbnailMaxPixelSize, number)
            CFRelease(number)
        }
        val image = CGImageSourceCreateThumbnailAtIndex(source, 0u, options)
        CFRelease(options)
        image ?: error("Could not decode image")
        try {
            return cgImageToBitmap(image)
        } finally {
            CGImageRelease(image)
        }
    } finally {
        CFRelease(source)
        CFRelease(data)
    }
}

private inline fun cfDictionary(fill: (CFMutableDictionaryRef) -> Unit): CFMutableDictionaryRef {
    val dict = CFDictionaryCreateMutable(null, 4, kCFTypeDictionaryKeyCallBacks.ptr, kCFTypeDictionaryValueCallBacks.ptr)
        ?: error("Out of memory")
    fill(dict)
    return dict
}

/** Draws [image] into sRGB RGBA pixels and wraps them as a Skia bitmap. */
private fun cgImageToBitmap(image: CGImageRef): ImageBitmap {
    val width = CGImageGetWidth(image).toInt()
    val height = CGImageGetHeight(image).toInt()
    val rowBytes = width * 4
    val pixels = ByteArray(rowBytes * height)
    val colorSpace = CGColorSpaceCreateWithName(kCGColorSpaceSRGB)
    pixels.usePinned { pinned ->
        val context = CGBitmapContextCreate(
            pinned.addressOf(0), width.convert(), height.convert(), 8u, rowBytes.convert(), colorSpace,
            CGImageAlphaInfo.kCGImageAlphaPremultipliedLast.value or kCGBitmapByteOrder32Big,
        ) ?: error("Could not draw image")
        CGContextDrawImage(context, CGRectMake(0.0, 0.0, width.toDouble(), height.toDouble()), image)
        CGContextRelease(context)
    }
    CGColorSpaceRelease(colorSpace)
    val info = ImageInfo(width, height, ColorType.RGBA_8888, ColorAlphaType.PREMUL)
    val bitmap = Bitmap()
    bitmap.allocPixels(info)
    bitmap.installPixels(info, pixels, rowBytes)
    return bitmap.asComposeImageBitmap()
}

// Skia's WEBP encoder switches to lossless at quality 100.
internal actual val canWriteLosslessWebp: Boolean = true

internal actual fun argbToImageBitmap(pixels: IntArray, width: Int, height: Int): ImageBitmap {
    val bytes = ByteArray(pixels.size * 4)
    for (i in pixels.indices) {
        val p = pixels[i]
        val o = i * 4
        bytes[o] = p.toByte()
        bytes[o + 1] = (p shr 8).toByte()
        bytes[o + 2] = (p shr 16).toByte()
        bytes[o + 3] = (p ushr 24).toByte()
    }
    val info = ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.UNPREMUL)
    return Image.makeRaster(info, bytes, width * 4).toComposeImageBitmap()
}

internal actual fun encodePhoto(image: ImageBitmap, format: PhotoFormat, quality: Int, lossless: Boolean): ByteArray {
    val bitmap = image.asSkiaBitmap()
    val q = if (lossless && format == PhotoFormat.Webp) 100 else quality.coerceIn(1, 100)
    val skiaFormat = when (format) {
        PhotoFormat.Jpeg -> EncodedImageFormat.JPEG
        PhotoFormat.Png -> EncodedImageFormat.PNG
        PhotoFormat.Webp -> EncodedImageFormat.WEBP
        // ImageIO for the formats it writes on this device (BMP and TIFF too, natively), Kotlin for the rest.
        else -> {
            val type = ImageIoTypes[format]
            if (type != null && type in imageIoWritable && format != PhotoFormat.Gif && format != PhotoFormat.Ico) {
                return encodeWithImageIo(bitmap, type, format, if (format.hasQuality) q else null)
            }
            return encodeInKotlin(image, format, q) ?: error("${format.label} can't be written on this device")
        }
    }
    return Image.makeFromBitmap(bitmap).encodeToData(skiaFormat, q)?.bytes
        ?: error("Could not encode ${format.label}")
}

/**
 * Skia has no HEIC, AVIF, JPEG 2000 or JXL encoder; ImageIO does, where this device has one.
 * [quality] 1–100 sets the lossy compression; TIFF is written LZW-compressed (lossless).
 */
private fun encodeWithImageIo(bitmap: Bitmap, type: String, format: PhotoFormat, quality: Int?): ByteArray {
    val width = bitmap.width
    val height = bitmap.height
    val rowBytes = width * 4
    val info = ImageInfo(width, height, ColorType.RGBA_8888, ColorAlphaType.PREMUL)
    val pixels = bitmap.readPixels(info, rowBytes, 0, 0) ?: error("Could not read pixels")
    val colorSpace = CGColorSpaceCreateWithName(kCGColorSpaceSRGB)
    val alphaInfo = if (format.hasAlpha) CGImageAlphaInfo.kCGImageAlphaPremultipliedLast else CGImageAlphaInfo.kCGImageAlphaNoneSkipLast
    val cgImage = pixels.usePinned { pinned ->
        val context = CGBitmapContextCreate(
            pinned.addressOf(0), width.convert(), height.convert(), 8u, rowBytes.convert(), colorSpace,
            alphaInfo.value or kCGBitmapByteOrder32Big,
        ) ?: error("Could not encode ${format.label}")
        val made = CGBitmapContextCreateImage(context)
        CGContextRelease(context)
        made
    } ?: error("Could not encode ${format.label}")
    CGColorSpaceRelease(colorSpace)

    val output = NSMutableData()
    val cfOutput = CFBridgingRetain(output) as CFMutableDataRef
    val cfType = CFStringCreateWithCString(null, type, kCFStringEncodingUTF8)
    try {
        val destination = CGImageDestinationCreateWithData(cfOutput, cfType, 1u, null)
            ?: error("${format.label} isn't supported on this device")
        val properties = cfDictionary { dict ->
            if (quality != null) {
                val number = memScoped {
                    val v = alloc<DoubleVar>().apply { value = quality / 100.0 }
                    CFNumberCreate(null, kCFNumberDoubleType, v.ptr)
                }
                CFDictionarySetValue(dict, kCGImageDestinationLossyCompressionQuality, number)
                CFRelease(number)
            }
            if (format == PhotoFormat.Tiff) {
                val tiff = cfDictionary { t ->
                    val lzw = memScoped {
                        val v = alloc<IntVar>().apply { value = 5 }
                        CFNumberCreate(null, kCFNumberIntType, v.ptr)
                    }
                    CFDictionarySetValue(t, kCGImagePropertyTIFFCompression, lzw)
                    CFRelease(lzw)
                }
                CFDictionarySetValue(dict, kCGImagePropertyTIFFDictionary, tiff)
                CFRelease(tiff)
            }
        }
        CGImageDestinationAddImage(destination, cgImage, properties)
        val ok = CGImageDestinationFinalize(destination)
        CFRelease(properties)
        CFRelease(destination)
        check(ok) { "Could not encode ${format.label}" }
    } finally {
        CGImageRelease(cgImage)
        CFRelease(cfType)
        CFRelease(cfOutput)
    }
    return output.toByteArray()
}

/**
 * Adds the file's own bytes as the asset's photo resource, so Photos keeps exactly what the tool
 * made (its format, quality and size) instead of re-encoding a `UIImage`.
 */
internal actual suspend fun saveEncodedPhotoToGallery(bytes: ByteArray, filename: String) {
    val data = bytes.toNSData()
    suspendCancellableCoroutine { continuation ->
        PHPhotoLibrary.sharedPhotoLibrary().performChanges(
            changeBlock = {
                val options = PHAssetResourceCreationOptions().apply { originalFilename = filename }
                PHAssetCreationRequest.creationRequestForAsset().addResourceWithType(PHAssetResourceTypePhoto, data, options)
            },
            completionHandler = { success, error: NSError? ->
                if (!continuation.isActive) return@performChanges
                if (success) {
                    continuation.resume(Unit)
                } else {
                    continuation.resumeWithException(IllegalStateException(error?.localizedDescription ?: "Could not save the image"))
                }
            },
        )
    }
}
