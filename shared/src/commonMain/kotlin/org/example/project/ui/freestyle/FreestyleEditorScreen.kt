package org.example.project.ui.freestyle

import org.example.project.ui.premium.ProOfferFeature
import photocollagemaker.shared.generated.resources.ic_stickers_editor
import org.example.project.ui.common.EditorIconSlotScale
import androidx.compose.ui.graphics.graphicsLayer
import org.example.project.data.billing.PremiumPack
import org.example.project.ui.premium.unlockedFor
import org.example.project.ui.text.TextLayersOverlay
import org.example.project.ui.text.TextToolOverlay
import org.example.project.ui.stickers.PlacedSticker
import org.example.project.ui.stickers.StickerLayersOverlay
import org.example.project.ui.stickers.StickersToolOverlay
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import org.example.project.ui.text.TextLayers
import org.example.project.i18n.tr
import io.github.fletchmckee.liquid.liquefiable
import io.github.fletchmckee.liquid.rememberLiquidState
import org.example.project.ui.common.DiscardChangesPopup
import org.example.project.ui.common.rememberDiscardChangesState
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.exclude
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.RoundedCorner
import androidx.compose.material.icons.outlined.SpaceDashboard
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.path
import org.example.project.ui.common.CenterFillSlider
import org.example.project.ui.common.ColorPickerDialog
import org.example.project.ui.common.ColorPickerFill
import org.example.project.ui.common.EditorPanelLayout
import org.example.project.ui.common.wholeNumberLabel
import org.example.project.ui.common.GlassButtonStyle
import org.example.project.ui.common.GlassTopBarButton
import org.example.project.ui.common.StickerFlightOverlay
import org.example.project.ui.common.UndoRedoButton
import org.example.project.ui.common.rememberSpringBounce
import org.example.project.ui.common.rememberStickerFlights
import org.example.project.ui.common.springBounce
import org.example.project.ui.common.topBar
import org.example.project.ui.preview.ThemePreviews
import org.jetbrains.compose.resources.vectorResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.IntOffset
import org.example.project.data.cache.AssetCache
import org.example.project.ui.common.DownloadStatus
import org.example.project.ui.common.NetworkImage
import org.example.project.ui.common.PreventScreenCapture
import org.example.project.ui.common.ProFeatureBar
import org.example.project.ui.common.drawImageCropped
import org.example.project.ui.layouteditor.LayoutArt
import org.example.project.ui.layouteditor.LayoutArtLoad
import org.example.project.ui.layouteditor.rememberArtTransition
import org.example.project.ui.layouteditor.rememberLayoutArtImage
import org.koin.compose.koinInject
import org.example.project.ui.shop.LocalOpenShop
import org.example.project.ui.shop.ShopPicks
import org.example.project.ui.shop.ShopTab
import org.example.project.ui.stickers.LibrarySearchButton
import org.jetbrains.compose.resources.painterResource
import photocollagemaker.shared.generated.resources.ic_border
import photocollagemaker.shared.generated.resources.ic_premium_icon
import photocollagemaker.shared.generated.resources.Res
import photocollagemaker.shared.generated.resources.ic_background
import photocollagemaker.shared.generated.resources.ic_redo
import photocollagemaker.shared.generated.resources.ic_sticker_editor
import photocollagemaker.shared.generated.resources.ic_undo

/** [icon] is composable so a tool can use a drawable resource, which only loads in composition. */
/**
 * [editorIcon]: [icon] is one of the photo editor's `ic_*_editor` icons, drawn enlarged by
 * [EditorIconSlotScale] so it looks as it does in the editor.
 */
private enum class FreestyleTool(
    private val englishLabel: String,
    val icon: @Composable () -> ImageVector,
    val editorIcon: Boolean = false,
) {
    Background("Background", { vectorResource(Res.drawable.ic_background) }),
    Stickers("Emoji", { vectorResource(Res.drawable.ic_stickers_editor) }, editorIcon = true),
    /** Opens the photo editor's Stickers tool over the screen, as Text opens the Text tool. */
    ServerStickers("Stickers", { vectorResource(Res.drawable.ic_sticker_editor) }, editorIcon = true),
    Border("Border", { vectorResource(Res.drawable.ic_border) }),
    Text("Text", { Icons.Outlined.TextFields }),
    ;

    /** In the app's current language; read it where it is shown, never keep it. */
    val label: String get() = tr(englishLabel)
}

/**
 * Fixed height of the tool panel above the tool row. Every panel fits it, so switching tools never
 * resizes the canvas — which would shift every layer, since positions are fractions of its height.
 */
private val ToolPanelHeight = 190.dp


@Composable
fun FreestyleEditorScreen(
    imagePaths: List<String>,
    onBack: () -> Unit,
    onOpenEditor: () -> Unit,
    onPremium: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FreestyleEditorViewModel = koinViewModel { parametersOf(imagePaths) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val texts by viewModel.texts.collectAsStateWithLifecycle()
    val stickers by viewModel.stickers.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val isPremium by viewModel.isPremium.collectAsStateWithLifecycle()
    val backgroundLoad by viewModel.backgroundArtCategories.collectAsStateWithLifecycle()
    val textMeasurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // The photo layer the open picker will replace; null means the pick adds a new layer.
    var replaceLayerId by remember { mutableStateOf<Long?>(null) }

    val imagePicker = rememberFilePickerLauncher(type = FileKitType.Image) { file ->
        val targetId = replaceLayerId
        if (file != null) {
            if (targetId != null) viewModel.replaceImage(targetId, file.path) else viewModel.addImage(file.path)
        }
        replaceLayerId = null
    }

    val discard = rememberDiscardChangesState(
        hasChanges = (uiState as? FreestyleEditorUiState.Ready)?.canUndo == true,
        onBack = onBack,
    )
    // The discard popup is Liquid Glass over the editor, so the editor is its liquefiable backdrop.
    val liquidState = rememberLiquidState()

    Box(modifier = modifier.fillMaxSize()) {
        FreestyleEditorContent(
            uiState = uiState,
            texts = texts,
            stickers = stickers,
            onClose = discard::requestBack,
            onDone = { canvasSizePx ->
                // A canvas that uses something premium shows a non-subscriber the paywall once, as
                // an offer. The canvas lives in the ViewModel, so it is still here when they come
                // back, and the next Done goes through whether or not they subscribed.
                // A premium background picture is a hard gate: the paywall every time. Anything
                // else premium is an offer, made once.
                if (viewModel.needsPremium || viewModel.consumePremiumOffer()) {
                    onPremium()
                } else {
                    scope.launch {
                        val applied = viewModel.applyFreestyle(
                            textMeasurer, canvasSizePx.width.toFloat(), canvasSizePx.height.toFloat(), density.density,
                        )
                        if (applied) onOpenEditor()
                    }
                }
            },
            onTransformLayer = viewModel::transformLayer,
            onScaleRotateLayer = viewModel::setLayerScaleRotation,
            onSelectLayer = viewModel::bringToFront,
            onDeleteLayer = viewModel::removeLayer,
            onImageAction = { targetId ->
                replaceLayerId = targetId
                imagePicker.launch()
            },
            onAddSticker = viewModel::addSticker,
            onOpenTextTool = { canvasSizePx, selectedTextId ->
                viewModel.openTextTool(
                    textMeasurer = textMeasurer,
                    previewWidthPx = canvasSizePx.width.toFloat(),
                    previewHeightPx = canvasSizePx.height.toFloat(),
                    previewDensity = density.density,
                    selectedTextId = selectedTextId,
                )
            },
            onOpenStickersTool = { canvasSizePx, selectedStickerId ->
                viewModel.openStickersTool(
                    textMeasurer = textMeasurer,
                    previewWidthPx = canvasSizePx.width.toFloat(),
                    previewHeightPx = canvasSizePx.height.toFloat(),
                    previewDensity = density.density,
                    selectedStickerId = selectedStickerId,
                )
            },
            onUndo = viewModel::undo,
            onRedo = viewModel::redo,
            onGestureEnd = viewModel::endGesture,
            onBackgroundChange = viewModel::updateBackground,
            backgroundLoad = backgroundLoad,
            // Only the background picture is gated here, which the Backgrounds pack unlocks too.
            isSubscribed = unlockedFor(PremiumPack.Backgrounds, isPremium),
            onLoadBackgroundArt = viewModel::loadBackgroundArt,
            onBackgroundArtSelected = viewModel::toggleBackgroundArt,
            onPremium = onPremium,
            onBorderWidthChange = viewModel::updateImageBorderWidth,
            onCornerRadiusChange = viewModel::updateImageCornerRadius,
            modifier = Modifier.liquefiable(liquidState),
        )

        // The photo editor's Text and Stickers tools, over the whole screen.
        TextToolOverlay(
            session = viewModel.textSession.value,
            isPremium = isPremium,
            onClose = viewModel::closeTextTool,
            onApply = viewModel::applyTexts,
            onOpenPremium = onPremium,
            // The live stickers sit under the texts, as Done bakes them.
            underlay = { StickerLayersOverlay(stickers, Modifier.fillMaxSize()) },
        )
        StickersToolOverlay(
            session = viewModel.stickersSession.value,
            isPremium = isPremium,
            onClose = viewModel::closeStickersTool,
            onApply = viewModel::applyStickers,
            onOpenPremium = onPremium,
        )

        DiscardChangesPopup(discard, liquidState)
    }
}

@Composable
private fun FreestyleEditorContent(
    uiState: FreestyleEditorUiState,
    texts: TextLayers?,
    stickers: List<PlacedSticker>,
    onClose: () -> Unit,
    onDone: (canvasSizePx: IntSize) -> Unit,
    onTransformLayer: (id: Long, panFraction: Offset, zoomDelta: Float, rotationDeltaDegrees: Float) -> Unit,
    onScaleRotateLayer: (id: Long, scale: Float, rotationDegrees: Float) -> Unit,
    onSelectLayer: (id: Long) -> Unit,
    onDeleteLayer: (id: Long) -> Unit,
    onImageAction: (replaceLayerId: Long?) -> Unit,
    onAddSticker: (String) -> Unit,
    onOpenTextTool: (canvasSizePx: IntSize, selectedTextId: Long?) -> Unit,
    onOpenStickersTool: (canvasSizePx: IntSize, selectedStickerId: Long?) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onGestureEnd: () -> Unit,
    onBackgroundChange: (FreestyleFill) -> Unit,
    backgroundLoad: LayoutArtLoad,
    isSubscribed: Boolean,
    onLoadBackgroundArt: () -> Unit,
    onBackgroundArtSelected: (LayoutArt) -> Unit,
    onPremium: () -> Unit,
    onBorderWidthChange: (layerId: Long?, width: Float) -> Unit,
    onCornerRadiusChange: (layerId: Long?, radius: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val chrome = freestyleChrome()
    val stickerFlights = rememberStickerFlights(FreestyleStickerBaseSizeSp)
    var selectedTool by remember { mutableStateOf(FreestyleTool.Background) }
    var selectedLayerId by remember { mutableStateOf<Long?>(null) }
    var canvasSizePx by remember { mutableStateOf(IntSize.Zero) }
    var showGuide by remember { mutableStateOf(false) }

    val freestyle = (uiState as? FreestyleEditorUiState.Ready)?.freestyle
    val canvasState = freestyle ?: FreestyleState()
    // The background picture, drawn as the bake draws it; a new one fades in over what was there
    // (the fill, or the picture before), read only in the draw so the stage isn't recomposed by it.
    val backgroundArt = rememberArtTransition(rememberLayoutArtImage(freestyle?.backgroundArt))
    val onPremiumBackground = freestyle?.backgroundArt?.isPremium == true && !isSubscribed
    PreventScreenCapture(enabled = onPremiumBackground)
    // Border edits and "Replace" target this photo; with none selected they act on every photo / add one.
    val selectedImageLayer = freestyle?.layers?.firstOrNull {
        it.id == selectedLayerId && it.content is FreestyleContent.ImageContent
    }
    val selectedImageId = selectedImageLayer?.id
    val openTextTool = { selectedTextId: Long? ->
        selectedLayerId = null
        onOpenTextTool(canvasSizePx, selectedTextId)
    }
    val openStickersTool = { selectedStickerId: Long? ->
        selectedLayerId = null
        onOpenStickersTool(canvasSizePx, selectedStickerId)
    }

    // One observer for the whole screen: any finger lift ends the drag/pinch/slider step in progress.
    Box(modifier = modifier.fillMaxSize().onGestureEnd(onGestureEnd)) {
        EditorPanelLayout(
            panelHeight = ToolPanelHeight,
            modifier = Modifier
                .background(chrome.surface)
                // The keyboard is left out on purpose: the Text tool's slides up over the editor, which
                // keeps its size under it (the canvas's size is what its layers are placed against).
                .windowInsetsPadding(WindowInsets.safeDrawing.exclude(WindowInsets.ime)),
            topBar = {
                FreestyleTopBar(
                    chrome = chrome,
                    canUndo = (uiState as? FreestyleEditorUiState.Ready)?.canUndo == true,
                    canRedo = (uiState as? FreestyleEditorUiState.Ready)?.canRedo == true,
                    doneEnabled = freestyle != null,
                    onClose = onClose,
                    onHelp = { showGuide = true },
                    onUndo = onUndo,
                    onRedo = onRedo,
                    onDone = { onDone(canvasSizePx) },
                )
            },
            stage = { stageModifier ->
                Box(
                    modifier = stageModifier
                        .drawBehind {
                            val fill = canvasState.background
                            if (backgroundArt.progress.value < 1f) drawFreestyleBackground(backgroundArt.previous, fill)
                            drawFreestyleBackground(backgroundArt.current, fill, alpha = backgroundArt.progress.value)
                        }
                        // Taps that reach the canvas (off every layer) deselect; layers consume their own taps.
                        .pointerInput(Unit) { detectTapGestures(onTap = { selectedLayerId = null }) },
                    contentAlignment = Alignment.Center,
                ) {
                    when (uiState) {
                        FreestyleEditorUiState.Loading -> CircularProgressIndicator(color = chrome.accent)

                        is FreestyleEditorUiState.Ready -> Box(modifier = Modifier.fillMaxSize()) {
                            FreestyleCanvas(
                                stickerFlights = stickerFlights,
                                layers = uiState.freestyle.layers,
                                chrome = chrome,
                                selectedLayerId = selectedLayerId,
                                onCanvasSizeChanged = { canvasSizePx = it },
                                // Texts are the Text tool's, over the canvas, not its layers.
                                onTextLayerDoubleTapped = {},
                                onLayerSelected = { id ->
                                    selectedLayerId = id
                                    onSelectLayer(id)
                                },
                                onLayerTransformed = onTransformLayer,
                                onLayerScaleRotated = onScaleRotateLayer,
                                onLayerDeleted = { id ->
                                    onDeleteLayer(id)
                                    selectedLayerId = null
                                },
                            )
                            // The Stickers tool's stickers, over every layer; a tap on one opens the tool on it.
                            StickerLayersOverlay(
                                stickers = stickers,
                                modifier = Modifier.fillMaxSize(),
                                onStickerTapped = { id -> openStickersTool(id) },
                            )
                            // Above every layer, as Done bakes them; a tap on one opens the Text tool on it.
                            if (texts != null) {
                                TextLayersOverlay(
                                    layers = texts,
                                    onTextTapped = { id -> openTextTool(id) },
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }

                        is FreestyleEditorUiState.Error -> Text(
                            text = uiState.message,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(24.dp),
                        )
                    }
                    // A premium background can be tried by anyone; for a non-subscriber this bar says
                    // so and leads to the paywall, as Done does. Over the canvas, not under it: a
                    // smaller canvas would move every layer, which are placed in fractions of it.
                    ProFeatureBar(
                        visible = onPremiumBackground,
                        feature = ProOfferFeature.Backgrounds,
                        modifier = Modifier.align(Alignment.BottomCenter).padding(12.dp),
                    )
                }
            },
            panel = {
                if (freestyle != null) {
                    when (selectedTool) {
                        FreestyleTool.Background -> BackgroundPanel(
                            chrome = chrome,
                            selected = freestyle.background,
                            selectedArt = freestyle.backgroundArt,
                            artLoad = backgroundLoad,
                            onSelected = onBackgroundChange,
                            onArtSelected = onBackgroundArtSelected,
                            onLoadArt = onLoadBackgroundArt,
                        )
                        FreestyleTool.Stickers -> StickersPanel(
                            chrome = chrome,
                            onStickerTapped = { emoji, from -> stickerFlights.launch(emoji, from) { onAddSticker(emoji) } },
                        )
                        FreestyleTool.Border -> BorderPanel(
                            chrome = chrome,
                            state = freestyle,
                            selectedImageLayer = selectedImageLayer,
                            onWidthChange = { onBorderWidthChange(selectedImageId, it) },
                            onRadiusChange = { onCornerRadiusChange(selectedImageId, it) },
                        )
                        // Open their tools over the screen instead of a panel (see onToolSelected).
                        FreestyleTool.Text, FreestyleTool.ServerStickers -> Unit
                    }
                }
            },
            tabs = { sideBySide ->
                FreestyleToolRow(
                    chrome = chrome,
                    selected = selectedTool,
                    enabled = freestyle != null,
                    replacing = selectedImageLayer != null,
                    onToolSelected = { tool ->
                        when (tool) {
                            FreestyleTool.Text -> openTextTool(null)
                            FreestyleTool.ServerStickers -> openStickersTool(null)
                            else -> selectedTool = tool
                        }
                    },
                    onImageAction = { onImageAction(selectedImageLayer?.id) },
                    // A little narrower in the side column; the row scrolls for what does not fit.
                    itemWidth = if (sideBySide) 70.dp else ToolItemWidth,
                )
            },
        )

        StickerFlightOverlay(stickerFlights)

        // Last, so it covers the whole editor, top bar included.
        if (showGuide) FreestyleGuideOverlay(onDismiss = { showGuide = false })
    }
}


/**
 * ✕, the title, then the guide's "?", undo/redo and the accent ✓, in the theme-aware [ToolTopBar]
 * styling. The title takes the leftover width so the bar never overflows.
 */
@Composable
private fun FreestyleTopBar(
    chrome: FreestyleChrome,
    canUndo: Boolean,
    canRedo: Boolean,
    doneEnabled: Boolean,
    onClose: () -> Unit,
    onHelp: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onDone: () -> Unit,
) {
    // A Row, not ToolTopBar's screen-centred Box: with the guide button there are four controls on
    // the right, too many to mirror with padding on the left without squeezing the title out on a
    // narrow phone. The title is centred in the space between ✕ and the guide button instead.
    Row(modifier = Modifier.topBar(), verticalAlignment = Alignment.CenterVertically) {
        GlassTopBarButton(
            icon = Icons.Filled.Close,
            contentDescription = tr("Close"),
            onClick = onClose,
            contentColor = chrome.content,
        )
        Text(
            text = tr("Freestyle"),
            color = chrome.content,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
        )
        GuideButton(tint = chrome.content, onClick = onHelp)
        Spacer(modifier = Modifier.width(4.dp))
        UndoRedoButton(
            icon = vectorResource(Res.drawable.ic_undo),
            contentDescription = tr("Undo"),
            enabled = canUndo,
            onClick = onUndo,
            tint = chrome.content,
        )
        Spacer(modifier = Modifier.width(8.dp))
        UndoRedoButton(
            icon = vectorResource(Res.drawable.ic_redo),
            contentDescription = tr("Redo"),
            enabled = canRedo,
            onClick = onRedo,
            tint = chrome.content,
        )
        Spacer(modifier = Modifier.width(8.dp))
        GlassTopBarButton(
            icon = Icons.Filled.Check,
            contentDescription = tr("Done"),
            onClick = onDone,
            enabled = doneEnabled,
            style = GlassButtonStyle.Primary,
        )
    }
}

/**
 * The "?" that opens the usage guide: a bare glyph like undo/redo beside it, but a size down, so
 * it reads as a quiet extra rather than a fourth editing control.
 */
@Composable
private fun GuideButton(tint: Color, onClick: () -> Unit) {
    val bounce = rememberSpringBounce()
    Box(
        modifier = Modifier
            .springBounce(bounce)
            .size(32.dp)
            .clip(CircleShape)
            .clickable(
                interactionSource = bounce.interactionSource,
                indication = LocalIndication.current,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Outlined.HelpOutline,
            contentDescription = tr("Help"),
            tint = tint,
            modifier = Modifier.size(20.dp),
        )
    }
}

private val ToolItemWidth = 78.dp

@Composable
private fun FreestyleToolRow(
    chrome: FreestyleChrome,
    selected: FreestyleTool,
    enabled: Boolean,
    replacing: Boolean,
    onToolSelected: (FreestyleTool) -> Unit,
    onImageAction: () -> Unit,
    itemWidth: Dp = ToolItemWidth,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 8.dp, vertical = 10.dp),
    ) {
        FreestyleTool.entries.forEach { tool ->
            ToolItem(
                chrome = chrome,
                icon = tool.icon(),
                iconScale = if (tool.editorIcon) EditorIconSlotScale else 1f,
                label = tool.label,
                selected = tool == selected,
                enabled = enabled,
                width = itemWidth,
                onClick = { onToolSelected(tool) },
            )
        }
        ToolItem(
            chrome = chrome,
            icon = if (replacing) Icons.Outlined.SwapHoriz else Icons.Outlined.AddPhotoAlternate,
            label = if (replacing) tr("Replace") else tr("Add Image"),
            selected = false,
            enabled = enabled,
            width = itemWidth,
            onClick = onImageAction,
        )
    }
}

@Composable
private fun ToolItem(
    chrome: FreestyleChrome,
    icon: ImageVector,
    label: String,
    selected: Boolean,
    enabled: Boolean,
    width: Dp,
    onClick: () -> Unit,
    iconScale: Float = 1f,
) {
    val tint = when {
        selected -> chrome.accent
        enabled -> chrome.content
        else -> chrome.muted
    }
    val bounce = rememberSpringBounce()
    Column(
        modifier = Modifier
            .springBounce(bounce)
            .width(width)
            .clip(RoundedCornerShape(10.dp))
            .clickable(
                interactionSource = bounce.interactionSource,
                indication = LocalIndication.current,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(24.dp).graphicsLayer {
                scaleX = iconScale
                scaleY = iconScale
            },
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = tint,
            maxLines = 1,
        )
    }
}


/**
 * The Background panel's tabs: flat colours (led by the custom colour picker), gradients, and the
 * server's background pictures.
 */
private enum class BackgroundTab(private val englishLabel: String) {
    Colour("Color"),
    Gradient("Gradient"),
    Picture("Background"),
    ;

    /** In the app's current language; read it where it is shown, never keep it. */
    val label: String get() = tr(englishLabel)
}

private val BackgroundSwatchSize = 52.dp
private val BackgroundSwatchSpacing = 10.dp

/** The height under the header every tab fills, so switching tabs never resizes the panel. */
private val BackgroundTabBodyHeight = BackgroundSwatchSize * 2 + BackgroundSwatchSpacing + 8.dp

/**
 * The canvas's background in three tabs. Color and Gradient set [selected], the fill, which takes a
 * picture off; Background lists the server's pictures ([artLoad], read when the tab first opens),
 * and tapping the one in use ([selectedArt]) again goes back to the fill. The fill is only ringed
 * while no picture covers it.
 */
@Composable
private fun BackgroundPanel(
    chrome: FreestyleChrome,
    selected: FreestyleFill,
    selectedArt: LayoutArt?,
    artLoad: LayoutArtLoad,
    onSelected: (FreestyleFill) -> Unit,
    onArtSelected: (LayoutArt) -> Unit,
    onLoadArt: () -> Unit,
) {
    // Opens on the tab holding the background in use. The panel is recreated each time the tool is picked.
    var tab by remember {
        mutableStateOf(
            when {
                selectedArt != null -> BackgroundTab.Picture
                selected is FreestyleFill.Gradient -> BackgroundTab.Gradient
                else -> BackgroundTab.Colour
            },
        )
    }
    LaunchedEffect(tab) { if (tab == BackgroundTab.Picture) onLoadArt() }
    var pickingColor by remember { mutableStateOf(false) }
    val selectedFill = selected.takeIf { selectedArt == null }
    val selectedColor = (selectedFill as? FreestyleFill.Solid)?.color

    Column {
        // No title: the selected Background tool below already says which panel this is.
        Box(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center,
        ) {
            BackgroundTabSwitch(chrome = chrome, selected = tab, onSelected = { tab = it })
        }
        if (tab == BackgroundTab.Picture) {
            BackgroundArtBody(
                chrome = chrome,
                load = artLoad,
                selected = selectedArt,
                onSelected = onArtSelected,
                onRetry = onLoadArt,
                modifier = Modifier.fillMaxWidth().height(BackgroundTabBodyHeight),
            )
        } else {
            LazyHorizontalGrid(
                rows = GridCells.Fixed(2),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(BackgroundSwatchSpacing),
                verticalArrangement = Arrangement.spacedBy(BackgroundSwatchSpacing),
                modifier = Modifier.fillMaxWidth().height(BackgroundTabBodyHeight),
            ) {
                if (tab == BackgroundTab.Colour) {
                    // Spans both rows, so the colour pairs after it stay aligned (shade over shade).
                    // Ringed while the background is a colour of the user's own.
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        BackgroundSwatch(
                            chrome = chrome,
                            selected = selectedColor != null && selectedColor !in FreestyleBackgroundColors,
                            onClick = { pickingColor = true },
                            height = BackgroundSwatchSize * 2 + BackgroundSwatchSpacing,
                        ) { ColorPickerFill(it) }
                    }
                    items(FreestyleBackgroundColors) { color ->
                        BackgroundSwatch(
                            chrome = chrome,
                            selected = color == selectedColor,
                            onClick = { onSelected(FreestyleFill.Solid(color)) },
                        ) { Box(modifier = it.background(color)) }
                    }
                } else {
                    items(FreestyleBackgroundGradients) { colors ->
                        val gradient = FreestyleFill.Gradient(colors)
                        BackgroundSwatch(chrome = chrome, selected = gradient == selectedFill, onClick = { onSelected(gradient) }) {
                            Box(modifier = it.background(gradient.brush))
                        }
                    }
                }
            }
        }
    }

    if (pickingColor) {
        ColorPickerDialog(
            initial = selectedColor ?: Color.White,
            onDismiss = { pickingColor = false },
            onPicked = {
                onSelected(FreestyleFill.Solid(it))
                pickingColor = false
            },
        )
    }
}

/**
 * The Background tab: a spinner while [load] is in flight, Retry if it failed, else one row of the
 * picked sub-category's pictures over a row of sub-category pills (every category's, in order:
 * the panel has no room for the layout editor's three levels), led by a search button that opens
 * the Shop's BG tab; "Use" on a pack there brings the tab back open on it.
 */
@Composable
internal fun BackgroundArtBody(
    chrome: FreestyleChrome,
    load: LayoutArtLoad,
    selected: LayoutArt?,
    onSelected: (LayoutArt) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    artSize: Dp = BackgroundArtSize,
) {
    when (load) {
        LayoutArtLoad.Loading -> Box(modifier = modifier, contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = chrome.accent, strokeWidth = 2.dp, modifier = Modifier.size(24.dp))
        }
        LayoutArtLoad.Failed -> Column(
            modifier = modifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(text = tr("Couldn't load backgrounds"), color = chrome.muted, fontSize = 13.sp)
            TextButton(onClick = onRetry) { Text(tr("Retry"), color = chrome.accent) }
        }
        is LayoutArtLoad.Ready -> {
            val subcategories = load.categories.flatMap { it.subcategories }
            // Opens on the sub-category of the picture in use, else the first.
            var subcategoryId by rememberSaveable {
                mutableStateOf(subcategories.firstOrNull { sub -> sub.items.any { it.id == selected?.id } }?.id)
            }
            val subcategory = subcategories.firstOrNull { it.id == subcategoryId } ?: subcategories.firstOrNull()
            val openShop = LocalOpenShop.current
            val picks: ShopPicks = koinInject()
            val pick by picks.pick.collectAsState()
            LaunchedEffect(pick) { picks.take(ShopTab.Backgrounds)?.let { subcategoryId = it.packId } }
            Column(modifier = modifier, verticalArrangement = Arrangement.Center) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(BackgroundSwatchSpacing),
                    modifier = Modifier.fillMaxWidth().height(artSize),
                ) {
                    items(subcategory?.items.orEmpty(), key = { it.id }) { art ->
                        BackgroundArtCell(
                            size = artSize,
                            chrome = chrome,
                            art = art,
                            selected = art.id == selected?.id,
                            onClick = { onSelected(art) },
                        )
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    item(key = "search") { LibrarySearchButton(onClick = { openShop(ShopTab.Backgrounds) }, size = 30.dp) }
                    items(subcategories, key = { it.id }) { sub ->
                        val isSelected = sub.id == subcategory?.id
                        Text(
                            text = sub.name,
                            color = if (isSelected) chrome.content else chrome.muted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (isSelected) chrome.accent.copy(alpha = 0.18f) else chrome.content.copy(alpha = 0.06f))
                                .clickable { subcategoryId = sub.id }
                                .padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

private val BackgroundArtSize = 76.dp

/** One background picture's thumbnail, ringed while [selected], crowned if premium. */
@Composable
private fun BackgroundArtCell(chrome: FreestyleChrome, art: LayoutArt, selected: Boolean, onClick: () -> Unit, size: Dp = BackgroundArtSize) {
    // The picture's download into the disk cache, started by a tap on a free one.
    val assetCache = koinInject<AssetCache>()
    val download by remember(art.imageUrl) { assetCache.progressOf(art.imageUrl) }.collectAsState(null)
    val kept by remember(art.imageUrl) { assetCache.keptOf(art.imageUrl) }.collectAsState(null)
    BackgroundSwatch(chrome = chrome, selected = selected, onClick = onClick, width = size, height = size) {
        Box(modifier = it) {
            NetworkImage(
                url = art.thumbnailUrl,
                contentDescription = art.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            if (art.isPremium) {
                Image(
                    painter = painterResource(Res.drawable.ic_premium_icon),
                    contentDescription = tr("Premium"),
                    modifier = Modifier.align(Alignment.TopEnd).padding(2.dp).size(16.dp),
                )
            }
            DownloadStatus(progress = download, kept = kept, size = 18.dp, modifier = Modifier.align(Alignment.BottomEnd).padding(2.dp))
        }
    }
}

/**
 * The canvas's background: [picture] cropped to fill it, or else [fill]; at [alpha] while it fades in
 * over the one before. The bake draws the same ([bakeFreestyle]).
 */
private fun DrawScope.drawFreestyleBackground(picture: ImageBitmap?, fill: FreestyleFill, alpha: Float = 1f) {
    if (picture != null) {
        drawImageCropped(picture, IntOffset.Zero, IntSize(size.width.toInt(), size.height.toInt()), alpha = alpha)
    } else {
        drawRect(brush = fill.brush, alpha = alpha)
    }
}

/** The Color / Gradient / Background pill switch in the panel's header; the selected one is a soft accent tint. */
@Composable
private fun BackgroundTabSwitch(chrome: FreestyleChrome, selected: BackgroundTab, onSelected: (BackgroundTab) -> Unit) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(chrome.content.copy(alpha = 0.06f))
            .padding(3.dp),
    ) {
        for (tab in BackgroundTab.entries) {
            val isSelected = tab == selected
            Text(
                text = tab.label,
                color = if (isSelected) chrome.content else chrome.muted,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (isSelected) chrome.accent.copy(alpha = 0.18f) else Color.Transparent)
                    .clickable { onSelected(tab) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
            )
        }
    }
}

/** [fill] paints the swatch inside its selection ring; it is handed the modifier that sizes it. */
@Composable
private fun BackgroundSwatch(
    chrome: FreestyleChrome,
    selected: Boolean,
    onClick: () -> Unit,
    width: Dp = BackgroundSwatchSize,
    height: Dp = BackgroundSwatchSize,
    fill: @Composable (Modifier) -> Unit,
) {
    val outer = RoundedCornerShape(12.dp)
    val inner = RoundedCornerShape(9.dp)
    val bounce = rememberSpringBounce()
    Box(
        modifier = Modifier
            .springBounce(bounce)
            .size(width = width, height = height)
            .clip(outer)
            .border(2.dp, if (selected) chrome.accent else Color.Transparent, outer)
            .clickable(
                interactionSource = bounce.interactionSource,
                indication = LocalIndication.current,
                onClick = onClick,
            )
            .padding(4.dp)
            .clip(inner)
            .border(1.dp, chrome.content.copy(alpha = 0.08f), inner),
    ) {
        fill(Modifier.matchParentSize())
    }
}


@Composable
private fun BorderPanel(
    chrome: FreestyleChrome,
    state: FreestyleState,
    selectedImageLayer: FreestyleLayer?,
    onWidthChange: (Float) -> Unit,
    onRadiusChange: (Float) -> Unit,
) {
    // With nothing selected the sliders edit every photo, so they start from the first one's values.
    val shown = selectedImageLayer ?: state.layers.firstOrNull { it.content is FreestyleContent.ImageContent }

    Column {
        PanelHeader(
            chrome = chrome,
            title = tr("Border"),
            trailing = if (selectedImageLayer != null) tr("Selected photo") else tr("All photos"),
        )
        Column(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            BorderSliderRow(
                chrome = chrome,
                icon = Icons.Outlined.SpaceDashboard,
                contentDescription = tr("Border width"),
                value = shown?.borderWidth ?: FreestyleDefaultBorderWidth,
                range = FreestyleBorderWidthRange,
                onValueChange = onWidthChange,
            )
            BorderSliderRow(
                chrome = chrome,
                icon = Icons.Outlined.RoundedCorner,
                contentDescription = tr("Corner radius"),
                value = shown?.cornerRadius ?: FreestyleDefaultCornerRadius,
                range = FreestyleCornerRadiusRange,
                onValueChange = onRadiusChange,
            )
        }
    }
}

@Composable
private fun BorderSliderRow(
    chrome: FreestyleChrome,
    icon: ImageVector,
    contentDescription: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
) {
    // Bottom-aligned, with the icon lifted to the middle of the slider's 40dp track: the slider
    // is taller than its track by the row of range labels above it.
    Row(verticalAlignment = Alignment.Bottom) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = chrome.content,
            modifier = Modifier.padding(bottom = 9.dp).size(22.dp),
        )
        CenterFillSlider(
            value = value,
            onValueChange = onValueChange,
            range = range,
            referenceValue = range.start,
            trackColor = chrome.track,
            fillColor = chrome.accent,
            thumbColor = chrome.accent,
            thumbWidth = 32.dp,
            thumbHeight = 18.dp,
            horizontalPadding = 24.dp,
            glassThumb = true,
            glassTint = if (chrome.isLight) Color.White.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.12f),
            valueLabel = ::wholeNumberLabel,
            modifier = Modifier.weight(1f),
        )
    }
}


@Preview
@Composable
private fun FreestyleEditorScreenPreview() {
    ThemePreviews {
        FreestyleEditorContent(
            uiState = FreestyleEditorUiState.Ready(FreestyleState()),
            texts = null,
            stickers = emptyList(),
            onClose = {},
            onDone = {},
            onTransformLayer = { _, _, _, _ -> },
            onScaleRotateLayer = { _, _, _ -> },
            onSelectLayer = {},
            onDeleteLayer = {},
            onImageAction = {},
            onAddSticker = {},
            onOpenTextTool = { _, _ -> },
            onOpenStickersTool = { _, _ -> },
            onUndo = {},
            onRedo = {},
            onGestureEnd = {},
            onBackgroundChange = {},
            backgroundLoad = LayoutArtLoad.Loading,
            isSubscribed = false,
            onLoadBackgroundArt = {},
            onBackgroundArtSelected = {},
            onPremium = {},
            onBorderWidthChange = { _, _ -> },
            onCornerRadiusChange = { _, _ -> },
        )
    }
}
