package org.example.project.ui.crop

import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.IntOffset
import kotlin.math.roundToInt
import org.example.project.ui.common.navSharedElement
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material3.Slider
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.min
import org.example.project.i18n.tr
import org.example.project.ui.common.EditorSidePanelWidth
import org.example.project.ui.common.ToolScaffold
import org.example.project.ui.common.isSideBySideEditor
import org.example.project.ui.common.ToolTopBar
import org.example.project.ui.preview.ThemePreviews
import org.jetbrains.compose.resources.vectorResource
import photocollagemaker.shared.generated.resources.Res
import photocollagemaker.shared.generated.resources.ic_flip_horizontally
import photocollagemaker.shared.generated.resources.ic_flip_vertically
import photocollagemaker.shared.generated.resources.ic_rotate_right

/** Gap between the photo and the edges of the grey stage, so the corner handles stay grabbable. */
internal val CropStageInset = 24.dp

/**
 * The full-screen crop UI (the background remover's first step): top bar, stage, ratio strip. The
 * photo editor's Crop tool is [CropTool], built from the same [CropState] and [CropStage].
 *
 * @param showTransformTools adds a rotate / flip-horizontal / flip-vertical row under the top bar,
 * see [CropState.transform].
 */
@Composable
internal fun CropContent(
    sourceImage: ImageBitmap?,
    onBack: () -> Unit,
    onCropConfirmed: (ImageBitmap) -> Unit,
    modifier: Modifier = Modifier,
    title: String = tr("Crop"),
    showTransformTools: Boolean = false,
    // When set, the area inside the crop rectangle is a shared element under this key, so it can
    // morph into the next screen's photo (the background remover's eraser).
    cropSharedKey: Any? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val state = remember(sourceImage) { CropState(sourceImage) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(scheme.surface)
            .safeDrawingPadding(),
    ) {
        val topBar: @Composable () -> Unit = {
            ToolTopBar(
                title = title,
                onClose = onBack,
                doneEnabled = state.canCrop,
                onDone = { state.crop()?.let(onCropConfirmed) },
            )
        }
        val transformRow: @Composable () -> Unit = {
            if (showTransformTools) {
                CropTransformRow(
                    enabled = state.image != null,
                    onRotate = { state.transform(1, flipHorizontal = false, flipVertical = false) },
                    onFlipHorizontal = { state.transform(0, flipHorizontal = true, flipVertical = false) },
                    onFlipVertical = { state.transform(0, flipHorizontal = false, flipVertical = true) },
                )
            }
        }
        val stage: @Composable (Modifier) -> Unit = { stageModifier ->
            CropStage(
                state = state,
                modifier = stageModifier.background(scheme.onSurface.copy(alpha = 0.08f)),
                cropSharedKey = cropSharedKey,
            )
        }
        val cropControls: @Composable () -> Unit = {
            CropRotationRuler(state)
            CropOptionsRow(state)
        }
        val ratioStrip: @Composable () -> Unit = {
            CropShapePicker(state = state, grid = false)
        }

        if (isSideBySideEditor(maxWidth, maxHeight)) {
            // A phone on its side: the photo takes the left at full height, the way the editor
            // lays out its tools, and the bars stack in a column on the right.
            Row(modifier = Modifier.fillMaxSize()) {
                stage(Modifier.weight(1f).fillMaxHeight())
                Column(modifier = Modifier.width(EditorSidePanelWidth).fillMaxHeight()) {
                    topBar()
                    Spacer(modifier = Modifier.weight(1f))
                    transformRow()
                    cropControls()
                    ratioStrip()
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                topBar()
                transformRow()
                stage(Modifier.fillMaxWidth().weight(1f))
                cropControls()
                ratioStrip()
            }
        }
    }
}

/** The photo with its draggable crop rect over it, inset from the edges by [CropStageInset]. */
@Composable
internal fun CropStage(state: CropState, modifier: Modifier = Modifier, cropSharedKey: Any? = null) {
    val scheme = MaterialTheme.colorScheme
    Box(modifier = modifier) {
        val image = state.image
        if (image != null) {
            CropCanvas(
                state = state,
                image = image,
                accent = scheme.primary,
                loupeBackground = scheme.surface,
                cropSharedKey = cropSharedKey,
            )
        } else {
            Text(
                text = tr("No image to crop"),
                color = scheme.onSurface,
                modifier = Modifier.align(Alignment.Center),
            )
        }
    }
}

/** The photo editor's Crop tool, opened inside the editor (see [ToolScaffold]). */
@Composable
internal fun CropTool(
    sourceImage: ImageBitmap,
    onClose: () -> Unit,
    onApply: (ImageBitmap) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val state = remember(sourceImage) { CropState(sourceImage) }

    ToolScaffold(modifier = modifier, photoInset = CropStageInset) {
        CropStage(
            state = state,
            modifier = Modifier
                .toolStage()
                .background(scheme.onSurface.copy(alpha = 0.08f)),
        )

        ToolPanel(
            title = tr("Crop"),
            onClose = onClose,
            onDone = { state.crop()?.let(onApply) },
            doneEnabled = state.canCrop,
        ) {
            // The rotation ruler sits right under ✕ / Crop / ✓, above the crop options.
            CropRotationRuler(state)
            CropOptionsRow(state)
            CropShapePicker(
                state = state,
                grid = sideBySide,
                stripPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 12.dp),
                modifier = if (sideBySide) Modifier.weight(1f) else Modifier,
            )
        }
    }
}

/** Rotate 90° clockwise, flip horizontally and flip vertically, as outlined square buttons. */
@Composable
private fun CropTransformRow(
    enabled: Boolean,
    onRotate: () -> Unit,
    onFlipHorizontal: () -> Unit,
    onFlipVertical: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterHorizontally),
    ) {
        CropTransformButton(vectorResource(Res.drawable.ic_rotate_right), tr("Rotate"), enabled, onRotate)
        CropTransformButton(vectorResource(Res.drawable.ic_flip_horizontally), tr("Flip horizontally"), enabled, onFlipHorizontal)
        CropTransformButton(vectorResource(Res.drawable.ic_flip_vertically), tr("Flip vertically"), enabled, onFlipVertical)
    }
}

@Composable
private fun CropTransformButton(icon: ImageVector, contentDescription: String, enabled: Boolean, onClick: () -> Unit) {
    val onSurface = MaterialTheme.colorScheme.onSurface
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(shape)
            .border(width = 1.dp, color = onSurface.copy(alpha = if (enabled) 0.7f else 0.25f), shape = shape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (enabled) onSurface else onSurface.copy(alpha = 0.35f),
            modifier = Modifier.size(22.dp),
        )
    }
}

/** [RotationRuler] bound to [state]. */
@Composable
private fun CropRotationRuler(state: CropState) {
    RotationRuler(
        value = state.rotation,
        onValueChange = state::updateRotation,
        onRotateQuarterTurn = state::rotateQuarterTurn,
        enabled = state.image != null,
        modifier = Modifier.padding(top = 4.dp),
    )
}

/**
 * The crop's switches, as toggle chips: free corners (perspective crop), dragging the crop area,
 * keeping the crop on the photo, and the magnifier.
 */
@Composable
private fun CropOptionsRow(state: CropState) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        CropOptionChip(Icons.Rounded.CropFree, tr("Free corners"), state.freeCorners) { state.changeFreeCorners(!state.freeCorners) }
        CropOptionChip(Icons.Rounded.OpenWith, tr("Move area"), state.moveAreaEnabled) { state.changeMoveArea(!state.moveAreaEnabled) }
        CropOptionChip(Icons.Rounded.FitScreen, tr("Fit to image"), state.coerceToImage) { state.changeCoerceToImage(!state.coerceToImage) }
        CropOptionChip(Icons.Rounded.ZoomIn, tr("Magnifier"), state.magnifierEnabled) { state.changeMagnifier(!state.magnifierEnabled) }
    }
}

@Composable
private fun CropOptionChip(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(10.dp)
    val tint by animateColorAsState(if (selected) scheme.primary else scheme.onSurface.copy(alpha = 0.75f))
    val border by animateColorAsState(if (selected) scheme.primary else scheme.onSurface.copy(alpha = 0.25f))
    val fill by animateColorAsState(if (selected) scheme.primary.copy(alpha = 0.12f) else Color.Transparent)
    Row(
        modifier = Modifier
            .height(34.dp)
            .clip(shape)
            .background(fill)
            .border(width = 1.dp, color = border, shape = shape)
            .toggleable(value = selected, role = Role.Switch, onValueChange = { onClick() })
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
        Text(text = label, color = tint, fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1)
    }
}

private enum class CropShapeTab { Ratio, Mask }

/**
 * The crop's shape: a Ratio tab (the presets, plus a Custom chip whose width:height the user types)
 * and a Crop mask tab (shapes the crop is cut to, with a radius slider for the rounded and
 * cut-corner ones), as ImageToolbox's aspect ratio selector and crop mask selection. Both shape the
 * rectangle crop, so they are dimmed in free corners mode and picking one leaves it.
 *
 * @param grid lays the ratios out as [AspectRatioGrid], for the side column of a phone on its side.
 */
@Composable
private fun CropShapePicker(
    state: CropState,
    grid: Boolean,
    modifier: Modifier = Modifier,
    stripPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
) {
    var tab by remember { mutableStateOf(CropShapeTab.Ratio) }
    Column(modifier = modifier.dimmedWhen(state.freeCorners)) {
        CropShapeTabs(selected = tab, onSelected = { tab = it })
        val listModifier = if (grid) Modifier.weight(1f) else Modifier
        when (tab) {
            CropShapeTab.Ratio -> {
                if (grid) {
                    AspectRatioGrid(
                        options = AspectRatioOptions,
                        selected = state.selectedOption,
                        onSelected = state::selectOption,
                        onCustomSelected = state::selectCustomRatio,
                        modifier = listModifier,
                    )
                } else {
                    AspectRatioStrip(
                        options = AspectRatioOptions,
                        selected = state.selectedOption,
                        onSelected = state::selectOption,
                        onCustomSelected = state::selectCustomRatio,
                        contentPadding = stripPadding,
                    )
                }
                AnimatedVisibility(visible = state.selectedOption.custom && !state.freeCorners) {
                    CustomRatioEditor(state)
                }
            }
            CropShapeTab.Mask -> {
                CropMaskStrip(state = state, grid = grid, contentPadding = stripPadding, modifier = listModifier)
                AnimatedVisibility(visible = state.mask.cornerShape != null && !state.freeCorners) {
                    MaskRadiusSlider(state)
                }
            }
        }
    }
}

@Composable
private fun CropShapeTabs(selected: CropShapeTab, onSelected: (CropShapeTab) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        CropShapeTabLabel(tr("Ratio"), selected == CropShapeTab.Ratio) { onSelected(CropShapeTab.Ratio) }
        CropShapeTabLabel(tr("Crop mask"), selected == CropShapeTab.Mask) { onSelected(CropShapeTab.Mask) }
    }
}

@Composable
private fun CropShapeTabLabel(label: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val color by animateColorAsState(if (selected) scheme.primary else scheme.onSurface.copy(alpha = 0.6f))
    val indicator by animateColorAsState(if (selected) scheme.primary else Color.Transparent)
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .semantics { this.selected = selected }
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text = label, color = color, fontSize = 13.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
        Spacer(modifier = Modifier.height(4.dp))
        Box(modifier = Modifier.width(24.dp).height(2.dp).clip(RoundedCornerShape(1.dp)).background(indicator))
    }
}

/** The Custom ratio chip: a frame with a "customize" glyph, labelled with the typed ratio once chosen. */
@Composable
private fun CustomRatioChip(selected: AspectRatioOption, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val isSelected = selected.custom
    val tint = if (isSelected) scheme.primary else scheme.onSurface
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(modifier = Modifier.height(48.dp), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier.size(36.dp).border(width = 1.5.dp, color = tint, shape = RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(imageVector = Icons.Rounded.DashboardCustomize, contentDescription = null, tint = tint, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (isSelected) selected.label else tr("Custom"),
            color = tint,
            fontSize = 10.sp,
            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

/** Width : height fields for the custom ratio; every valid change re-fits the crop at once. */
@Composable
private fun CustomRatioEditor(state: CropState) {
    var width by remember { mutableStateOf(state.customRatioWidth.formatRatioPart()) }
    var height by remember { mutableStateOf(state.customRatioHeight.formatRatioPart()) }
    fun apply() {
        val w = width.replace(',', '.').toFloatOrNull() ?: return
        val h = height.replace(',', '.').toFloatOrNull() ?: return
        state.updateCustomRatio(w, h)
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RatioNumberField(label = tr("Width"), value = width, onValueChange = { width = it; apply() })
        Text(text = ":", color = MaterialTheme.colorScheme.onSurface, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        RatioNumberField(label = tr("Height"), value = height, onValueChange = { height = it; apply() })
    }
}

@Composable
private fun RatioNumberField(label: String, value: String, onValueChange: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val focusManager = LocalFocusManager.current
    val shape = RoundedCornerShape(10.dp)
    // Focusing the field selects its number, so typing replaces it rather than adding digits to it.
    var field by remember { mutableStateOf(TextFieldValue(value)) }
    if (field.text != value) field = field.copy(text = value, selection = TextRange(value.length))
    var selectAllOnFocus by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .width(120.dp)
            .height(40.dp)
            .clip(shape)
            .border(width = 1.dp, color = scheme.onSurface.copy(alpha = 0.25f), shape = shape)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = label, color = scheme.onSurface.copy(alpha = 0.6f), fontSize = 11.sp, maxLines = 1)
        BasicTextField(
            value = field,
            onValueChange = { input ->
                if (selectAllOnFocus) {
                    // The tap that focused the field placed a caret; keep the whole number selected.
                    selectAllOnFocus = false
                    if (input.text == field.text) {
                        field = input.copy(selection = TextRange(0, input.text.length))
                        return@BasicTextField
                    }
                }
                // Digits and one decimal separator, a handful of characters.
                val cleaned = input.text.filter { it.isDigit() || it == '.' || it == ',' }.take(6)
                if (cleaned.count { it == '.' || it == ',' } > 1) return@BasicTextField
                field = input.copy(text = cleaned, selection = TextRange(minOf(input.selection.end, cleaned.length)))
                if (cleaned != value) onValueChange(cleaned)
            },
            singleLine = true,
            textStyle = TextStyle(color = scheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.End),
            cursorBrush = SolidColor(scheme.primary),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
            modifier = Modifier
                .weight(1f)
                .onFocusChanged { focus ->
                    if (focus.isFocused) {
                        field = field.copy(selection = TextRange(0, field.text.length))
                        selectAllOnFocus = true
                    }
                }
                .semantics { contentDescription = label },
        )
    }
}

/** The crop masks as filled shape swatches; the selected one is outlined in the accent. */
@Composable
private fun CropMaskStrip(state: CropState, grid: Boolean, contentPadding: PaddingValues, modifier: Modifier = Modifier) {
    val swatch: @Composable (CropMask) -> Unit = { mask -> CropMaskSwatch(mask, state) }
    if (grid) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(56.dp),
            modifier = modifier.fillMaxWidth(),
            contentPadding = PaddingValues(12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            gridItems(CropMasks, key = { it.id }) { mask -> Box(contentAlignment = Alignment.Center) { swatch(mask) } }
        }
    } else {
        LazyRow(
            modifier = modifier.fillMaxWidth(),
            contentPadding = contentPadding,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(CropMasks, key = { it.id }) { mask -> swatch(mask) }
        }
    }
}

@Composable
private fun CropMaskSwatch(mask: CropMask, state: CropState) {
    val scheme = MaterialTheme.colorScheme
    val selected = mask.id == state.mask.id
    val shape = RoundedCornerShape(12.dp)
    val border by animateColorAsState(if (selected) scheme.primary else scheme.onSurface.copy(alpha = 0.2f))
    val fill by animateColorAsState(if (selected) scheme.primary.copy(alpha = 0.12f) else Color.Transparent)
    val tint by animateColorAsState(if (selected) scheme.primary else scheme.onSurface.copy(alpha = 0.75f))
    Box(
        modifier = Modifier
            .size(52.dp)
            .clip(shape)
            .background(fill)
            .border(width = if (selected) 1.5.dp else 1.dp, color = border, shape = shape)
            .semantics { this.selected = selected; contentDescription = tr("Crop mask") }
            .clickable { state.selectMask(mask) },
        contentAlignment = Alignment.Center,
    ) {
        val swatchShape = if (selected) state.maskShape else mask.shape
        Box(modifier = Modifier.size(30.dp).background(tint, swatchShape))
    }
}

/** The rounded / cut-corner masks' radius, 0–50 % of the crop's shorter side. */
@Composable
private fun MaskRadiusSlider(state: CropState) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = tr("Radius"), color = scheme.onSurface.copy(alpha = 0.75f), fontSize = 12.sp)
        Slider(
            value = state.maskCornerPercent.toFloat(),
            onValueChange = { state.updateMaskCornerPercent(it.roundToInt()) },
            valueRange = 0f..50f,
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
        )
        Text(
            text = "${state.maskCornerPercent}%",
            color = scheme.onSurface,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.End,
            modifier = Modifier.width(36.dp),
        )
    }
}

/** Ratios don't apply to free corners; picking one switches back to the rectangle crop. */
private fun Modifier.dimmedWhen(dimmed: Boolean): Modifier = alpha(if (dimmed) 0.45f else 1f)

@Composable
internal fun AspectRatioStrip(
    options: List<AspectRatioOption>,
    selected: AspectRatioOption,
    onSelected: (AspectRatioOption) -> Unit,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 20.dp),
    modifier: Modifier = Modifier,
    // When set, a Custom chip follows the first option (Free): the user types their own ratio.
    onCustomSelected: (() -> Unit)? = null,
) {
    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEachIndexed { index, option ->
            item {
                AspectRatioChip(option = option, selected = option == selected, onClick = { onSelected(option) })
            }
            if (index == 0 && onCustomSelected != null) {
                item { CustomRatioChip(selected = selected, onClick = onCustomSelected) }
            }
        }
    }
}

/**
 * [AspectRatioStrip]'s options as a grid that scrolls vertically, for the tall side column of a
 * phone on its side, where a single row would leave most of the column empty.
 */
@Composable
internal fun AspectRatioGrid(
    options: List<AspectRatioOption>,
    selected: AspectRatioOption,
    onSelected: (AspectRatioOption) -> Unit,
    modifier: Modifier = Modifier,
    onCustomSelected: (() -> Unit)? = null,
) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(AspectRatioGridCellWidth),
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEachIndexed { index, option ->
            item {
                Box(contentAlignment = Alignment.Center) {
                    AspectRatioChip(option = option, selected = option == selected, onClick = { onSelected(option) })
                }
            }
            if (index == 0 && onCustomSelected != null) {
                item {
                    Box(contentAlignment = Alignment.Center) { CustomRatioChip(selected = selected, onClick = onCustomSelected) }
                }
            }
        }
    }
}

/** Wide enough for the widest chip frame and its label. */
private val AspectRatioGridCellWidth = 72.dp

/**
 * A rounded frame shaped like the ratio it stands for, with the platform glyph inside (or "Free"
 * for free-form) and the ratio label underneath.
 */
@Composable
private fun AspectRatioChip(option: AspectRatioOption, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val tint = if (selected) scheme.primary else scheme.onSurface
    val frame = ratioFrameSize(option.ratio)

    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // Fixed-height slot so frames of different heights stay vertically centered on one line
        // and their labels share a baseline.
        Box(modifier = Modifier.height(48.dp), contentAlignment = Alignment.Center) {
            Box(
                modifier = Modifier
                    // A worded frame (Free, or the Stickers tool's Original) widens to fit its word.
                    .then(if (option.ratio == null) Modifier.heightIn(min = frame.height).widthIn(min = frame.width) else Modifier.size(frame))
                    .border(width = 1.5.dp, color = tint, shape = RoundedCornerShape(6.dp))
                    .then(if (option.ratio == null) Modifier.padding(horizontal = 5.dp) else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    option.ratio == null -> Text(text = tr(option.label), color = tint, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    option.platform != null -> PlatformGlyph(platform = option.platform, color = tint)
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            // Free already shows its label inside the frame; an empty line keeps the row aligned.
            text = if (option.ratio == null) "" else option.label,
            color = tint,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
        )
    }
}

/**
 * Chip frame size for [ratio]: wide ratios grow to 42dp wide, tall ones to 46dp high, from a 34dp
 * square baseline. Free-form uses a slightly larger square to fit its label.
 */
private fun ratioFrameSize(ratio: Float?): DpSize {
    if (ratio == null) return DpSize(36.dp, 36.dp)
    return if (ratio >= 1f) {
        val width = minOf(34.dp * ratio, 42.dp)
        DpSize(width, width / ratio)
    } else {
        val height = minOf(34.dp / ratio, 46.dp)
        DpSize(height * ratio, height)
    }
}

/** Simple outline marks for the platform a ratio is meant for, drawn rather than shipped as assets. */
@Composable
private fun PlatformGlyph(platform: RatioPlatform, color: Color) {
    Canvas(modifier = Modifier.size(14.dp)) {
        val stroke = Stroke(width = 1.3.dp.toPx())
        when (platform) {
            RatioPlatform.Instagram -> {
                drawRoundRect(color, cornerRadius = CornerRadius(4.dp.toPx()), style = stroke)
                drawCircle(color, radius = size.minDimension * 0.22f, style = stroke)
                drawCircle(color, radius = 0.9.dp.toPx(), center = Offset(size.width * 0.76f, size.height * 0.24f))
            }
            RatioPlatform.YouTube -> {
                val height = size.height * 0.72f
                val top = (size.height - height) / 2f
                drawRoundRect(color, topLeft = Offset(0f, top), size = Size(size.width, height), cornerRadius = CornerRadius(3.dp.toPx()), style = stroke)
                val play = Path().apply {
                    moveTo(size.width * 0.42f, size.height * 0.36f)
                    lineTo(size.width * 0.66f, size.height * 0.5f)
                    lineTo(size.width * 0.42f, size.height * 0.64f)
                    close()
                }
                drawPath(play, color)
            }
        }
    }
}

@Preview
@Composable
private fun CropScreenPreview() {
    ThemePreviews {
        CropContent(sourceImage = ImageBitmap(360, 480), onBack = {}, onCropConfirmed = {})
    }
}
