package org.example.project.ui.phototools

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.vinceglb.filekit.FileKit
import io.github.vinceglb.filekit.PlatformFile
import io.github.vinceglb.filekit.cacheDir
import io.github.vinceglb.filekit.div
import io.github.vinceglb.filekit.path
import io.github.vinceglb.filekit.readBytes
import io.github.vinceglb.filekit.write
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.example.project.data.AppSettings
import org.example.project.data.SavedImageHandoff
import org.example.project.i18n.tr
import org.example.project.ui.common.userMessage
import kotlin.time.Clock

/** The longest side of the before/after pictures the screen shows. */
private const val PreviewSide = 1600

/** How many photos a premium batch may hold. */
const val PhotoToolBatchMax = 30

data class PhotoToolUiState(
    val paths: List<String>,
    val selected: Int = 0,
    val settings: PhotoToolSettings,
    val thumbnails: Map<String, ImageBitmap> = emptyMap(),
    /** The selected photo as picked, and as the tool makes it (null for Split's grid, which is drawn over [original]). */
    val original: ImageBitmap? = null,
    val result: ImageBitmap? = null,
    val originalBytes: Long = 0,
    val originalSize: PixelSize? = null,
    val originalFormat: PhotoFormat? = null,
    val resultBytes: Long = 0,
    val resultSize: PixelSize? = null,
    val resultFormat: PhotoFormat? = null,
    val pieceCount: Int = 0,
    val processing: Boolean = true,
    val saving: Boolean = false,
    val error: String? = null,
)

sealed interface PhotoToolEvent {
    /** One file was saved; [sharePath] is its cache copy for the share screen. */
    data class SavedOne(val sharePath: String) : PhotoToolEvent
    data class SavedMany(val count: Int) : PhotoToolEvent
    /** A file the photo library can't hold (QOI, ICO, …): the screen asks where to save it, then calls [PhotoToolViewModel.exportTo]. */
    data class SaveToFile(val name: String, val extension: String) : PhotoToolEvent
    data class Failed(val message: String) : PhotoToolEvent
}

/**
 * Runs one Photo Tool over the picked photos. The selected photo is processed again (after a
 * short pause, cancelling the previous run) whenever a setting changes, so the numbers under the
 * preview are the real file the Save button writes. Save runs the same code over every photo.
 */
class PhotoToolViewModel(
    val tool: PhotoTool,
    imagePaths: List<String>,
    settings: AppSettings,
    private val handoff: SavedImageHandoff,
) : ViewModel() {

    val isPremium: StateFlow<Boolean> = settings.isPremium

    private val _state = MutableStateFlow(
        PhotoToolUiState(
            paths = imagePaths,
            // Compress opens on half quality at the photo's own size: a worthwhile saving that
            // still looks like the photo. Resize opens on half the photo, its own quality left high.
            settings = if (tool == PhotoTool.Compress) {
                PhotoToolSettings(quality = CompressQualityRange.last / 2, percentUnit = true, width = 100, height = 100)
            } else {
                PhotoToolSettings()
            },
        ),
    )
    val state: StateFlow<PhotoToolUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<PhotoToolEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<PhotoToolEvent> = _events.asSharedFlow()

    /** The decoded photo last used, so a setting change doesn't read and decode the file again. */
    private var cached: Pair<String, SourcePhoto>? = null
    private val sourceLock = Mutex()
    private var previewJob: Job? = null

    /** The pieces the preview last made, with the photo and settings they're for, so Save needn't encode them again. */
    private var lastRun: Triple<String, PhotoToolSettings, List<PhotoPiece>>? = null

    init {
        loadThumbnails(imagePaths)
        reprocess(immediately = true)
    }

    fun updateSettings(change: (PhotoToolSettings) -> PhotoToolSettings) {
        val next = change(_state.value.settings)
        if (next == _state.value.settings) return
        _state.update { it.copy(settings = next) }
        reprocess()
    }

    fun select(index: Int) {
        if (index == _state.value.selected || index !in _state.value.paths.indices) return
        _state.update { it.copy(selected = index, original = null, result = null) }
        reprocess(immediately = true)
    }

    /** Adds photos to the batch (premium; the screen gates it). */
    fun addPhotos(paths: List<String>) {
        val fresh = paths.filter { it !in _state.value.paths }
        if (fresh.isEmpty()) return
        _state.update { it.copy(paths = (it.paths + fresh).take(PhotoToolBatchMax)) }
        loadThumbnails(fresh)
    }

    fun remove(index: Int) {
        val s = _state.value
        if (s.paths.size <= 1 || index !in s.paths.indices) return
        val paths = s.paths.toMutableList().apply { removeAt(index) }
        val selected = when {
            index < s.selected -> s.selected - 1
            index == s.selected -> s.selected.coerceAtMost(paths.lastIndex)
            else -> s.selected
        }
        _state.update {
            if (index == s.selected) it.copy(paths = paths, selected = selected, original = null, result = null)
            else it.copy(paths = paths, selected = selected)
        }
        if (index == s.selected) reprocess(immediately = true)
    }

    private fun loadThumbnails(paths: List<String>) {
        viewModelScope.launch(Dispatchers.Default) {
            for (path in paths) {
                val thumb = runCatching { decodePhoto(PlatformFile(path).readBytes(), maxSide = 200) }.getOrNull() ?: continue
                _state.update { it.copy(thumbnails = it.thumbnails + (path to thumb)) }
            }
        }
    }

    private suspend fun source(path: String): SourcePhoto = sourceLock.withLock {
        cached?.takeIf { it.first == path }?.second ?: run {
            val bytes = PlatformFile(path).readBytes()
            SourcePhoto(bytes, sniffPhotoFormat(bytes), decodePhoto(bytes)).also { cached = path to it }
        }
    }

    private fun reprocess(immediately: Boolean = false) {
        previewJob?.cancel()
        _state.update { it.copy(processing = true, error = null) }
        previewJob = viewModelScope.launch {
            if (!immediately) delay(300)
            val s = _state.value
            val path = s.paths.getOrNull(s.selected) ?: return@launch
            try {
                val update = withContext(Dispatchers.Default) {
                    val src = source(path)
                    val original = s.original ?: scaleImage(src.image, fitInside(src.size, PreviewSide))
                    val pieces = runPhotoTool(tool, s.settings, src)
                    lastRun = Triple(path, s.settings, pieces)
                    val first = pieces.first()
                    val result = if (tool == PhotoTool.Split && s.settings.split == SplitMode.Grid) null else previewOf(first, PreviewSide)
                    s.copy(
                        original = original,
                        result = result,
                        originalBytes = src.bytes.size.toLong(),
                        originalSize = src.size,
                        originalFormat = src.format,
                        resultBytes = pieces.sumOf { it.bytes.size.toLong() },
                        resultSize = PixelSize(first.width, first.height),
                        resultFormat = first.format,
                        pieceCount = pieces.size,
                        processing = false,
                    )
                }
                // Only what this run computed; settings or the batch may have moved on meanwhile.
                _state.update {
                    if (it.paths.getOrNull(it.selected) != path) it else it.copy(
                        original = update.original,
                        result = update.result,
                        originalBytes = update.originalBytes,
                        originalSize = update.originalSize,
                        originalFormat = update.originalFormat,
                        resultBytes = update.resultBytes,
                        resultSize = update.resultSize,
                        resultFormat = update.resultFormat,
                        pieceCount = update.pieceCount,
                        processing = false,
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                _state.update { it.copy(processing = false, error = e.userMessage(tr("Could not open this photo"))) }
            }
        }
    }

    /** Saves the selected photo's result, or every photo's when [all]. */
    fun save(all: Boolean) {
        if (_state.value.saving) return
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val s = _state.value
            val targets = if (all) s.paths else listOfNotNull(s.paths.getOrNull(s.selected))
            val stamp = Clock.System.now().toEpochMilliseconds()
            val event = runCatching {
                var count = 0
                var single: Pair<PhotoPiece, String>? = null
                pendingFiles.clear()
                targets.forEachIndexed { photoIndex, path ->
                    val pieces = lastRun?.takeIf { it.first == path && it.second == s.settings }?.third
                        ?: withContext(Dispatchers.Default) { runPhotoTool(tool, s.settings, source(path)) }
                    pieces.forEachIndexed { pieceIndex, piece ->
                        val name = fileName(stamp, photoIndex, targets.size, pieceIndex, pieces.size, piece.format)
                        if (piece.format in galleryPhotoFormats) {
                            saveEncodedPhotoToGallery(piece.bytes, name)
                            count++
                            if (single == null) single = piece to name
                        } else {
                            pendingFiles.addLast(name to piece.bytes)
                        }
                    }
                }
                val only = single
                if (pendingFiles.isNotEmpty()) {
                    savedToFiles = count
                    nextFileEvent()
                } else if (count == 1 && only != null) {
                    val (piece, name) = only
                    val copy = FileKit.cacheDir / name
                    copy.write(piece.bytes)
                    // The share screen shows this from its first frame instead of decoding the file
                    // (Skia on iOS can't read HEIC).
                    val shown = withContext(Dispatchers.Default) { previewOf(piece, 2048) }
                    handoff.put(copy.path, shown)
                    PhotoToolEvent.SavedOne(copy.path)
                } else {
                    PhotoToolEvent.SavedMany(count)
                }
            }.getOrElse { PhotoToolEvent.Failed(it.userMessage(tr("Could not save the image"))) }
            _state.update { it.copy(saving = false) }
            _events.emit(event)
        }
    }

    /** Files waiting for the user to pick where they go, as (file name, bytes). */
    private val pendingFiles = ArrayDeque<Pair<String, ByteArray>>()
    private var savedToFiles = 0

    private fun nextFileEvent(): PhotoToolEvent {
        val (name, _) = pendingFiles.first()
        return PhotoToolEvent.SaveToFile(name.substringBeforeLast('.'), name.substringAfterLast('.'))
    }

    /** Writes the next waiting file to [file] (the user's pick; `null` if they cancelled, which drops the rest). */
    fun exportTo(file: PlatformFile?) {
        val next = pendingFiles.removeFirstOrNull() ?: return
        viewModelScope.launch {
            if (file == null) {
                pendingFiles.clear()
                if (savedToFiles > 0) _events.emit(PhotoToolEvent.SavedMany(savedToFiles))
                return@launch
            }
            val ok = runCatching { file.write(next.second) }.isSuccess
            if (ok) savedToFiles++ else _events.emit(PhotoToolEvent.Failed(tr("Could not save the image")))
            _events.emit(if (pendingFiles.isNotEmpty() && ok) nextFileEvent() else PhotoToolEvent.SavedMany(savedToFiles))
            if (!ok) pendingFiles.clear()
        }
    }

    private fun fileName(stamp: Long, photo: Int, photos: Int, piece: Int, pieces: Int, format: PhotoFormat): String {
        val base = "${tool.name.lowercase()}_$stamp"
        val photoPart = if (photos > 1) "_${(photo + 1).toString().padStart(2, '0')}" else ""
        val piecePart = if (pieces > 1) "_${(piece + 1).toString().padStart(2, '0')}" else ""
        return "$base$photoPart$piecePart.${format.extension}"
    }
}

/**
 * What the screen shows for [piece]: the file decoded, so a lossy format shows its real loss, or
 * the pixels that were encoded when this device can't read the format back (QOI, TIFF on
 * Android, …) or it is an icon set (whose first image would be 16 px).
 */
internal fun previewOf(piece: PhotoPiece, maxSide: Int): ImageBitmap {
    val decoded = if (piece.format == PhotoFormat.Ico) null else runCatching { decodePhoto(piece.bytes, maxSide) }.getOrNull()
    return decoded ?: scaleImage(piece.pixels, fitInside(PixelSize(piece.pixels.width, piece.pixels.height), maxSide))
}

private fun fitInside(size: PixelSize, maxSide: Int): PixelSize {
    val side = maxOf(size.width, size.height)
    if (side <= maxSide) return size
    val f = maxSide.toDouble() / side
    return PixelSize((size.width * f).toInt().coerceAtLeast(1), (size.height * f).toInt().coerceAtLeast(1))
}
