package org.example.project.ui.phototools

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ozi.nextgen.compose.ads_kmp.OziAds
import com.ozi.nextgen.compose.ads_manager.remote_config.model.AdPlacementKeys
import io.github.vinceglb.filekit.dialogs.FileKitDialogSettings
import io.github.vinceglb.filekit.dialogs.FileKitMode
import io.github.vinceglb.filekit.dialogs.compose.rememberFileSaverLauncher
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.path
import org.example.project.data.ads.AdPoints
import org.example.project.i18n.tr
import org.example.project.ui.common.ApplyingEffect
import org.example.project.ui.common.ApplyingIndicator
import org.example.project.ui.common.BottomBannerAd
import org.example.project.ui.common.EditorSidePanelWidth
import org.example.project.ui.common.isSideBySideEditor
import org.example.project.ui.common.readableWidth
import org.example.project.ui.templates.TemplatesTopBar
import org.example.project.ui.text.PanelSegmentedTabs
import org.jetbrains.compose.resources.painterResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import photocollagemaker.shared.generated.resources.Res
import photocollagemaker.shared.generated.resources.ic_premium_icon
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.OpenInFull
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import org.example.project.ui.common.GlassButtonStyle
import org.example.project.ui.common.GlassTopBarButton
import org.example.project.ui.common.TopBarButtonSize
import org.jetbrains.compose.resources.vectorResource
import photocollagemaker.shared.generated.resources.ic_aspect_ratio
import photocollagemaker.shared.generated.resources.ic_before_after
import kotlin.math.max
import kotlin.math.roundToInt

internal val ToolAccent = Color(0xFF8B5CF6)

/**
 * One Photo Tool (Resize, Compress, Convert or Split) over the photos picked for it: the result
 * previewed (hold it to see the original), its real size against the original's, the tool's
 * options, and Save. A batch of photos and the custom targets are premium.
 */
@Composable
fun PhotoToolScreen(
    tool: PhotoTool,
    imagePaths: List<String>,
    onBack: () -> Unit,
    onSaved: (sharePath: String) -> Unit,
    onOpenPremium: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PhotoToolViewModel = koinViewModel { parametersOf(tool, imagePaths) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isPremium by viewModel.isPremium.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val saveToFile = rememberFileSaverLauncher(FileKitDialogSettings.createDefault()) { file -> viewModel.exportTo(file) }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is PhotoToolEvent.SavedOne -> onSaved(event.sharePath)
                is PhotoToolEvent.SavedMany -> snackbar.showSnackbar(tr("{0} photos saved", event.count))
                is PhotoToolEvent.SaveToFile -> saveToFile.launch(event.name, defaultExtension = event.extension)
                is PhotoToolEvent.Failed -> snackbar.showSnackbar(event.message)
            }
        }
    }
    val addPhotos = rememberFilePickerLauncher(
        type = FileKitType.Image,
        mode = FileKitMode.Multiple(maxItems = PhotoToolBatchMax),
    ) { files -> if (!files.isNullOrEmpty()) viewModel.addPhotos(files.map { it.path }) }

    var adInFlight by remember { mutableStateOf(false) }
    val save: (Boolean) -> Unit = { all ->
        if (isPremium) {
            viewModel.save(all)
        } else if (!adInFlight) {
            // As the other tools' saves: the in-app interstitial first (it always calls back,
            // shown or not), then the save.
            adInFlight = true
            OziAds.interstitial.showAndLoadForPlacement(
                placementKey = AdPlacementKeys.INTERNAL_APP_INTERSTITIAL,
                point = AdPoints.INTERNAL_APP_INTERSTITIAL_PHOTO_TOOLS,
                onComplete = {
                    adInFlight = false
                    viewModel.save(all)
                },
            )
        }
    }

    PhotoToolContent(
        tool = tool,
        state = state,
        isPremium = isPremium,
        snackbar = snackbar,
        onBack = onBack,
        onOpenPremium = onOpenPremium,
        onSettings = viewModel::updateSettings,
        onSelect = viewModel::select,
        onRemove = viewModel::remove,
        onAddPhotos = { if (isPremium) addPhotos.launch() else onOpenPremium() },
        onSave = { save(state.paths.size > 1) },
        modifier = modifier,
    )
}

@Composable
private fun PhotoToolContent(
    tool: PhotoTool,
    state: PhotoToolUiState,
    isPremium: Boolean,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
    onOpenPremium: () -> Unit,
    onSettings: ((PhotoToolSettings) -> PhotoToolSettings) -> Unit,
    onSelect: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onAddPhotos: () -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    // Every tool but Split shows what it did under the preview, in the design's own two-column
    // form; Split makes several files, which that row has no room for, and shows nothing.
    val sizesUnderPreview = tool != PhotoTool.Split
    var fullscreen by remember { mutableStateOf(false) }
    // Every tool but Resize is drawn with a cross: one screen, closed rather than stepped out of.
    val backIcon = if (tool == PhotoTool.Resize) Icons.AutoMirrored.Filled.KeyboardArrowLeft else Icons.Filled.Close
    Box(modifier = modifier.fillMaxSize().background(scheme.background)) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
            val sideBySide = isSideBySideEditor(maxWidth, maxHeight)
            val screenHeight = maxHeight
            val preview: @Composable (Modifier) -> Unit = { m ->
                PhotoToolPreview(tool, state, onSettings, sizesUnderPreview, { fullscreen = true }, m)
            }
            val controls: @Composable (Modifier) -> Unit = { m ->
                Column(m, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    BatchStrip(state, isPremium, onSelect, onRemove, onAddPhotos)
                    when (tool) {
                        PhotoTool.Resize -> ResizeControls(state, onSettings)
                        PhotoTool.Compress -> CompressOptions(state, onSettings)
                        PhotoTool.Convert -> ConvertOptions(state.settings, onSettings)
                        PhotoTool.Split -> SplitOptions(state, isPremium, onSettings, onOpenPremium)
                    }
                }
            }
            // The tick in the top bar is the only Save: it replaces the full-width button the
            // screen used to end with, which the redesign gives to the options instead.
            val saveAction: @Composable () -> Unit = {
                if (state.saving) {
                    Box(modifier = Modifier.size(TopBarButtonSize), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = ToolAccent, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                    }
                } else {
                    GlassTopBarButton(
                        icon = Icons.Filled.Check,
                        contentDescription = if (state.paths.size > 1) tr("Save all ({0})", state.paths.size) else tr("Save"),
                        onClick = onSave,
                        style = GlassButtonStyle.Primary,
                        enabled = !state.processing && state.error == null,
                        accentColor = ToolAccent,
                    )
                }
            }
            if (sideBySide) {
                Row(modifier = Modifier.fillMaxSize()) {
                    preview(Modifier.weight(1f).fillMaxHeight())
                    Column(modifier = Modifier.width(EditorSidePanelWidth).fillMaxHeight()) {
                        TemplatesTopBar(title = tool.title, onBack = onBack, onGoPro = onOpenPremium, backIcon = backIcon, action = saveAction)
                        controls(
                            Modifier.weight(1f).verticalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    TemplatesTopBar(title = tool.title, onBack = onBack, onGoPro = onOpenPremium, backIcon = backIcon, action = saveAction)
                    preview(Modifier.weight(1f).fillMaxWidth())
                    // Capped, or long options would take the whole height from the preview (a
                    // Column measures its unweighted children first).
                    Column(
                        modifier = Modifier
                            .readableWidth()
                            .heightIn(max = screenHeight * 0.42f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        controls(Modifier.fillMaxWidth())
                    }
                    if (!isPremium) BottomBannerAd(point = AdPoints.INTERNAL_APP_BANNER_PHOTO_TOOLS)
                }
            }
        }
        SnackbarHost(hostState = snackbar, modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }
    if (fullscreen) {
        (state.result ?: state.original)?.let { FullscreenPreview(it, tool.title) { fullscreen = false } }
    }
}

/**
 * The result (or, held down, the original). Split's grid is drawn over the original instead; Image
 * Cutting shows the original with its pivot lines to drag, and the cut result while held.
 * [sizesUnderPreview] puts Resize's "Original size → New Size" line under the picture, in the same
 * panel, as the design has it.
 */
@Composable
private fun PhotoToolPreview(
    tool: PhotoTool,
    state: PhotoToolUiState,
    onSettings: OnSettings,
    sizesUnderPreview: Boolean,
    onExpand: () -> Unit,
    modifier: Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    var holding by remember { mutableStateOf(false) }
    val cut = tool == PhotoTool.Split && state.settings.split == SplitMode.Cut
    Column(
        modifier = modifier.background(scheme.surfaceContainerHigh).padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .pointerInput(cut) {
                    // Image Cutting handles its own touches on the photo (dragging a line, or holding).
                    if (cut) return@pointerInput
                    detectTapGestures(onPress = {
                        holding = true
                        tryAwaitRelease()
                        holding = false
                    })
                },
            contentAlignment = Alignment.Center,
        ) {
            val shown: ImageBitmap? = when {
                cut -> if (holding) state.result ?: state.original else state.original
                holding -> state.original
                else -> state.result ?: state.original
            }
            if (shown != null) {
                Box(modifier = Modifier.aspectRatio(shown.width.toFloat() / shown.height)) {
                    // ImageToolbox's applying effect: the picture springs into a shimmering
                    // placeholder while the tool works on it, and back once the new result is in.
                    // (Image Cutting previews the original, so only its held result waits.)
                    ApplyingEffect(
                        processing = state.processing && (if (cut) holding else !holding),
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (cut) Modifier.cutGestures(state.settings, onSettings) { holding = it } else Modifier),
                        shape = RoundedCornerShape(12.dp),
                    ) {
                        Image(
                            bitmap = shown,
                            contentDescription = tool.title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)),
                        )
                        if (tool == PhotoTool.Split && !holding) {
                            if (cut) CutOverlay(state.settings) else SplitGridOverlay(state.settings.splitColumns, state.settings.splitRows)
                        }
                    }
                    // Split's own gestures own the picture, so it keeps the wording below instead.
                    if (tool != PhotoTool.Split) {
                        PreviewOverlayButton(
                            icon = vectorResource(Res.drawable.ic_before_after),
                            contentDescription = tr("Press and hold to compare with the original"),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.align(Alignment.TopStart).padding(8.dp),
                        )
                        PreviewOverlayButton(
                            icon = Icons.Filled.OpenInFull,
                            contentDescription = tr("View full screen"),
                            shape = CircleShape,
                            onClick = onExpand,
                            modifier = Modifier.align(Alignment.BottomEnd).padding(8.dp),
                        )
                    }
                }
            }
            when {
                state.error != null -> Text(state.error, color = scheme.error, fontSize = 14.sp)
                // Before there is a picture to cover, ImageToolbox's loader on its own.
                state.processing && shown == null -> ApplyingIndicator()
            }
            if (tool == PhotoTool.Split && cut && shown != null) {
                Text(
                    text = if (holding) tr("Result") else tr("Hold to see the result"),
                    color = Color.White,
                    fontSize = 12.sp,
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        if (sizesUnderPreview) PhotoSizeRow(tool, state)
    }
}

/**
 * What the tool did to the photo, under its preview, measured in what that tool is for: Resize in
 * pixels ("Original size 3000 × 2002 px → New size 1500 × 1001 px"), Compress and Convert in bytes
 * ("Original size 770 KB → New size 64 KB").
 */
@Composable
private fun PhotoSizeRow(tool: PhotoTool, state: PhotoToolUiState) {
    val before: String
    val after: String
    val afterLabel: String
    if (tool == PhotoTool.Resize) {
        val original = state.originalSize ?: return
        val result = state.resultSize ?: return
        before = "${original.width} × ${original.height} px"
        after = "${result.width} × ${result.height} px"
        afterLabel = tr("New size")
    } else {
        if (state.originalBytes <= 0L || state.resultBytes <= 0L) return
        before = formatBytes(state.originalBytes)
        after = formatBytes(state.resultBytes)
        afterLabel = if (tool == PhotoTool.Compress) tr("Compressed") else tr("New size")
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SizeColumn(tr("Original size"), before, Modifier.weight(1f))
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
            contentDescription = null,
            tint = ToolAccent,
            modifier = Modifier.size(20.dp),
        )
        SizeColumn(afterLabel, after, Modifier.weight(1f))
    }
}

@Composable
private fun SizeColumn(label: String, value: String, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = scheme.onSurfaceVariant, fontSize = 12.sp)
        Text(
            text = value,
            color = scheme.onSurface,
            fontSize = 16.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            modifier = Modifier.padding(top = 2.dp),
        )
    }
}

/**
 * A small button on the picture itself: pale, so it reads on a photo of any colour. With no
 * [onClick] it is a press-and-hold button, and the press is handled by the preview around it.
 */
@Composable
private fun PreviewOverlayButton(
    icon: ImageVector,
    contentDescription: String,
    shape: Shape,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    Box(
        modifier = modifier
            .size(32.dp)
            .clip(shape)
            .background(Color.White.copy(alpha = 0.85f))
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription, tint = Color(0xFF27252C), modifier = Modifier.size(18.dp))
    }
}

/** The picture on its own over the screen, pinch to zoom and drag to pan; tapping the X closes it. */
@Composable
private fun FullscreenPreview(image: ImageBitmap, title: String, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        var scale by remember { mutableStateOf(1f) }
        var offset by remember { mutableStateOf(Offset.Zero) }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        scale = (scale * zoom).coerceIn(1f, 6f)
                        // No panning while it fits the screen, so the picture can't be lost off-screen.
                        offset = if (scale <= 1f) Offset.Zero else offset + pan
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                bitmap = image,
                contentDescription = title,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y),
            )
            PreviewOverlayButton(
                icon = Icons.Filled.Close,
                contentDescription = tr("Close"),
                shape = CircleShape,
                onClick = onClose,
                modifier = Modifier.align(Alignment.TopEnd).safeDrawingPadding().padding(16.dp),
            )
        }
    }
}

@Composable
private fun SplitGridOverlay(columns: Int, rows: Int) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val stroke = 2.dp.toPx()
        for (c in 1 until columns) {
            val x = size.width * c / columns
            drawLine(Color.Black.copy(alpha = 0.35f), Offset(x, 0f), Offset(x, size.height), stroke * 2)
            drawLine(Color.White, Offset(x, 0f), Offset(x, size.height), stroke)
        }
        for (r in 1 until rows) {
            val y = size.height * r / rows
            drawLine(Color.Black.copy(alpha = 0.35f), Offset(0f, y), Offset(size.width, y), stroke * 2)
            drawLine(Color.White, Offset(0f, y), Offset(size.width, y), stroke)
        }
    }
}

/** The picked photos, when there are several, and "+" to add more (premium: a crown otherwise). */
@Composable
private fun BatchStrip(
    state: PhotoToolUiState,
    isPremium: Boolean,
    onSelect: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onAdd: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        itemsIndexed(state.paths) { index, path ->
            val selected = index == state.selected
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(scheme.surfaceVariant)
                    .border(if (selected) 2.dp else 0.dp, if (selected) ToolAccent else Color.Transparent, RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button) { onSelect(index) },
            ) {
                state.thumbnails[path]?.let {
                    Image(bitmap = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                }
                if (selected && state.paths.size > 1) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(3.dp)
                            .size(18.dp)
                            .clip(CircleShape)
                            .background(Color.Black.copy(alpha = 0.6f))
                            .clickable(role = Role.Button) { onRemove(index) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Filled.Close, contentDescription = tr("Remove"), tint = Color.White, modifier = Modifier.size(12.dp))
                    }
                }
            }
        }
        item {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .border(1.dp, scheme.outlineVariant, RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button, onClick = onAdd),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Add, contentDescription = tr("Add photos"), tint = scheme.onSurface)
                if (!isPremium) {
                    Image(
                        painter = painterResource(Res.drawable.ic_premium_icon),
                        contentDescription = tr("Premium"),
                        modifier = Modifier.align(Alignment.TopEnd).padding(3.dp).size(16.dp),
                    )
                }
            }
        }
    }
}

/**
 * Resize: the quick sizes, the unit, and the width and height. A quick size sets the photo's
 * longest side, so it means the same for a portrait photo as for a landscape one; the sizes are
 * pixel amounts, so they are only offered while the unit is px.
 */
@Composable
private fun ResizeControls(state: PhotoToolUiState, onSettings: OnSettings) {
    val s = state.settings
    val source = state.originalSize
    val target = source?.let { targetSizeBySize(it, s.unit, s.width, s.height, s.lockAspect) }
    val quickEnabled = !s.percentUnit && source != null
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        ResizeQuickPresets.forEach { px ->
            OptionChip(
                label = "$px px",
                // Lit when the photo really comes out at this size, so a chip whose number the
                // width no longer matches (typed over, or another chip picked) goes quiet.
                selected = quickEnabled && target != null && max(target.width, target.height) == px,
                enabled = quickEnabled,
                modifier = Modifier.weight(1f),
            ) {
                if (quickEnabled && source != null) {
                    onSettings { it.copy(width = widthForLongEdge(source, px), lockAspect = true) }
                }
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OptionChip("px", selected = !s.percentUnit) {
            onSettings {
                // Carries the picture over as it is now, so the preview doesn't jump on the switch.
                val t = source?.let { src -> targetSizeBySize(src, it.unit, it.width, it.height, it.lockAspect) }
                it.copy(percentUnit = false, width = t?.width ?: 1000, height = t?.height ?: 1000)
            }
        }
        OptionChip("%", selected = s.percentUnit) {
            onSettings {
                val pct = source?.let { src -> (it.width * 100.0 / src.width).roundToInt().coerceIn(1, 400) } ?: 50
                it.copy(percentUnit = true, width = pct, height = pct)
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NumberField(
            label = if (s.percentUnit) tr("Width %") else tr("Width"),
            value = s.width,
            onValue = { v -> onSettings { it.copy(width = v) } },
            modifier = Modifier.weight(1f),
        )
        AspectLinkButton(locked = s.lockAspect) {
            onSettings {
                it.copy(
                    lockAspect = !it.lockAspect,
                    // Unlocking starts the height where the locked one left it, not at a stale number.
                    height = target?.let { t -> if (it.percentUnit) it.width else t.height } ?: it.height,
                )
            }
        }
        NumberField(
            label = if (s.percentUnit) tr("Height %") else tr("Height"),
            // Locked, the height follows the photo's aspect and can't be typed.
            value = if (s.lockAspect) (if (s.percentUnit) s.width else target?.height ?: s.height) else s.height,
            onValue = { v -> onSettings { it.copy(height = v) } },
            enabled = !s.lockAspect,
            modifier = Modifier.weight(1f),
        )
    }
}

/** The link between Width and Height: lit while the photo keeps its proportions. */
@Composable
private fun AspectLinkButton(locked: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(shape)
            .border(1.dp, if (locked) ToolAccent else scheme.outlineVariant, shape)
            .clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = vectorResource(Res.drawable.ic_aspect_ratio),
            contentDescription = tr("Lock aspect ratio"),
            tint = if (locked) ToolAccent else scheme.onSurfaceVariant,
            modifier = Modifier.size(22.dp),
        )
    }
}

/**
 * Compress: how much detail the photo keeps, and how much of its size. Both are percentages, and
 * the labels say what they come to — the quality in words, the size in pixels.
 */
@Composable
private fun CompressOptions(state: PhotoToolUiState, onSettings: OnSettings) {
    val s = state.settings
    val quality = s.quality.coerceIn(CompressQualityRange)
    ToolSlider(
        label = tr("Photo quality: {0}", compressQualityOf(quality).label),
        value = quality,
        range = CompressQualityRange,
        onValue = { v -> onSettings { it.copy(quality = v) } },
        valueText = { "$it%" },
    )
    // The slider is a percentage of the photo, so it reads the same for every photo of a batch;
    // the label is this photo's own result in pixels.
    val percent = s.width.coerceIn(CompressDimensionsRange)
    val target = state.resultSize ?: state.originalSize
    ToolSlider(
        label = if (target == null) tr("Photo dimensions") else tr("Photo dimensions: {0} × {1}", target.width, target.height),
        value = percent,
        range = CompressDimensionsRange,
        onValue = { v -> onSettings { it.copy(percentUnit = true, lockAspect = true, width = v, height = v) } },
        valueText = { "$it%" },
    )
}

@Composable
private fun ConvertOptions(s: PhotoToolSettings, onSettings: ((PhotoToolSettings) -> PhotoToolSettings) -> Unit) {
    // A format this device can't write is shown, dimmed; tapping it says why instead of picking it.
    SectionLabel(tr("Convert to"))
    FormatChips(selected = s.format) { picked -> onSettings { it.copy(convertFormat = picked.ordinal) } }
    val format = s.format.takeIf { it in writablePhotoFormats } ?: PhotoFormat.Jpeg
    val lossless = format == PhotoFormat.Webp && s.trueLossless && canWriteLosslessWebp
    if (format.hasQuality && !lossless) QualitySlider(s, format, onSettings)
    // What a format can and can't do goes under the slider the design ends on, not between the
    // picker and it.
    if (format == PhotoFormat.Webp && canWriteLosslessWebp) LosslessWebpRow(s, onSettings)
    formatHint(format)?.let { Hint(it) }
    if (format !in galleryPhotoFormats) Hint(tr("Photos can't hold {0} files, so Save asks where to put the file.", format.label))
}

/**
 * Every format ImageToolbox offers, in its order, on one row that scrolls — there are twelve, and
 * wrapped they would push the quality slider off the screen. One this device can't write is shown
 * dimmed; tapping it says why instead of picking it.
 */
@Composable
internal fun FormatChips(selected: PhotoFormat, onSelect: (PhotoFormat) -> Unit) {
    var unavailable by remember { mutableStateOf<PhotoFormat?>(null) }
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(ConvertFormats) { format ->
            val writable = format in writablePhotoFormats
            OptionChip(format.label, selected = writable && selected == format, enabled = writable) {
                if (writable) {
                    unavailable = null
                    onSelect(format)
                } else {
                    unavailable = format
                }
            }
        }
    }
    unavailable?.let { Hint(tr("{0} can't be written on this device: it needs an encoder this system doesn't have.", it.label)) }
}

/** What each format is good for, where the quality slider doesn't say it. */
private fun formatHint(format: PhotoFormat): String? = when (format) {
    PhotoFormat.Png, PhotoFormat.Bmp, PhotoFormat.Tiff, PhotoFormat.Qoi ->
        tr("{0} is lossless: it keeps every pixel, so files are larger.", format.label)
    PhotoFormat.Ico -> tr("ICO holds the photo at 16 to 256 px, each fitted on a transparent square.")
    PhotoFormat.Gif -> tr("GIF holds at most 256 colors: lower quality uses fewer.")
    else -> null
}

@Composable
private fun SplitOptions(
    state: PhotoToolUiState,
    isPremium: Boolean,
    onSettings: ((PhotoToolSettings) -> PhotoToolSettings) -> Unit,
    onOpenPremium: () -> Unit,
) {
    val s = state.settings
    PanelSegmentedTabs(
        labels = SplitMode.entries.map { it.label },
        selectedIndex = s.split.ordinal,
        onSelected = { i -> onSettings { it.copy(splitMode = i) } },
    )
    if (s.split == SplitMode.Cut) {
        CutOptions(s, onSettings)
        return
    }
    SectionLabel(tr("Grid"))
    // Custom leads the row, as the design has it, and the presets follow it on the same scrolling
    // line rather than wrapping onto a second one.
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            OptionChip(tr("Custom"), selected = s.customGrid, premium = !isPremium) {
                if (isPremium) onSettings { it.copy(customGrid = true) } else onOpenPremium()
            }
        }
        items(SplitPresets) { grid ->
            OptionChip(
                "${grid.width}×${grid.height}",
                selected = !s.customGrid && s.splitColumns == grid.width && s.splitRows == grid.height,
                leading = { GridGlyph(grid.width, grid.height) },
            ) { onSettings { it.copy(splitColumns = grid.width, splitRows = grid.height, customGrid = false) } }
        }
    }
    // Custom's own two numbers: the one thing under the row, and only once it is picked.
    if (s.customGrid) {
        Stepper(tr("Columns"), s.splitColumns) { v -> onSettings { it.copy(splitColumns = v) } }
        Stepper(tr("Rows"), s.splitRows) { v -> onSettings { it.copy(splitRows = v) } }
    }
}

/**
 * The result's encoder options: lossless WEBP when the result is WEBP, and the quality of any lossy
 * result (a lossless one, such as PNG kept as PNG, has none).
 */
@Composable
private fun EncoderOptions(state: PhotoToolUiState, onSettings: ((PhotoToolSettings) -> PhotoToolSettings) -> Unit) {
    val s = state.settings
    val webp = state.resultFormat == PhotoFormat.Webp && canWriteLosslessWebp
    if (webp) LosslessWebpRow(s, onSettings)
    val format = state.resultFormat
    if (format?.hasQuality != false && !(webp && s.trueLossless)) QualitySlider(s, format ?: PhotoFormat.Jpeg, onSettings)
}

/** The quality of a lossy write, on the app's glassy editor slider, in [format]'s range. */
@Composable
internal fun QualitySlider(s: PhotoToolSettings, format: PhotoFormat, onSettings: ((PhotoToolSettings) -> PhotoToolSettings) -> Unit) {
    val range = format.qualityRange
    ToolSlider(label = tr("Quality"), value = s.quality.coerceIn(range), range = range, onValue = { v -> onSettings { it.copy(quality = v) } })
}

@Composable
internal fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = modifier)
}

@Composable
internal fun Hint(text: String) {
    Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
}

@Composable
internal fun OptionChip(
    label: String,
    selected: Boolean,
    premium: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.4f)
            .clip(RoundedCornerShape(50))
            .background(if (selected) ToolAccent else scheme.surfaceVariant)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
    ) {
        leading?.invoke()
        Text(
            text = label,
            color = if (selected) Color.White else scheme.onSurfaceVariant,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            // A chip sharing a row evenly ([modifier] weighted) stays one line and clips rather
            // than wrapping its number onto a second one.
            softWrap = false,
        )
        if (premium) {
            Image(painter = painterResource(Res.drawable.ic_premium_icon), contentDescription = tr("Premium"), modifier = Modifier.size(14.dp))
        }
    }
}

/** A tiny columns × rows grid drawn in the chip's text colour. */
@Composable
private fun GridGlyph(columns: Int, rows: Int) {
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier = Modifier.size(14.dp)) {
        val s = 1.4.dp.toPx()
        drawRect(color, style = androidx.compose.ui.graphics.drawscope.Stroke(s))
        for (c in 1 until columns) {
            val x = size.width * c / columns
            drawLine(color, Offset(x, 0f), Offset(x, size.height), s)
        }
        for (r in 1 until rows) {
            val y = size.height * r / rows
            drawLine(color, Offset(0f, y), Offset(size.width, y), s)
        }
    }
}

/** A digits-only field that reports each valid, positive value as it is typed. */
@Composable
private fun NumberField(
    label: String,
    value: Int,
    onValue: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    var text by remember(value) { mutableStateOf(value.toString()) }
    OutlinedTextField(
        value = text,
        onValueChange = { typed ->
            val digits = typed.filter { it.isDigit() }.take(6)
            text = digits
            digits.toIntOrNull()?.takeIf { it > 0 }?.let(onValue)
        },
        enabled = enabled,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = ToolAccent, focusedLabelColor = ToolAccent, cursorColor = ToolAccent),
        modifier = modifier,
    )
}

@Composable
private fun Stepper(label: String, value: Int, onValue: (Int) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        SectionLabel(label, Modifier.weight(1f))
        IconButton(onClick = { onValue((value - 1).coerceAtLeast(1)) }, enabled = value > 1) {
            Icon(Icons.Filled.Remove, contentDescription = tr("Fewer"))
        }
        Text("$value", color = MaterialTheme.colorScheme.onSurface, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        IconButton(onClick = { onValue((value + 1).coerceAtMost(SplitMaxCount)) }, enabled = value < SplitMaxCount) {
            Icon(Icons.Filled.Add, contentDescription = tr("More"))
        }
    }
}

