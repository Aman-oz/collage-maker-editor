package org.example.project.ui.phototools

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.example.project.i18n.tr
import org.example.project.ui.common.CenterFillSlider
import org.example.project.ui.common.wholeNumberLabel
import org.example.project.ui.text.PanelSegmentedTabs

internal typealias OnSettings = ((PhotoToolSettings) -> PhotoToolSettings) -> Unit

/**
 * The app's glassy editor slider (the one under Filters and Adjust), filled from the start of
 * [range], with the value floating over the thumb while it is dragged.
 */
@Composable
internal fun ToolSlider(
    label: String,
    value: Int,
    range: IntRange,
    onValue: (Int) -> Unit,
    modifier: Modifier = Modifier,
    valueText: (Int) -> String = { it.toString() },
) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionLabel(label, Modifier.weight(1f))
            Text(valueText(value), color = scheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        CenterFillSlider(
            value = value.toFloat(),
            onValueChange = { v -> onValue(v.toInt().coerceIn(range.first, range.last)) },
            range = range.first.toFloat()..range.last.toFloat(),
            referenceValue = range.first.toFloat(),
            trackColor = scheme.onSurface.copy(alpha = 0.12f),
            fillColor = ToolAccent,
            thumbColor = ToolAccent,
            thumbWidth = 32.dp,
            thumbHeight = 18.dp,
            horizontalPadding = 0.dp,
            glassThumb = true,
            glassTint = if (scheme.surface.luminance() > 0.5f) Color.White.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.12f),
            valueLabel = { wholeNumberLabel(it) },
            showRangeLabels = false,
        )
    }
}

/** A titled section that folds away, so the advanced options don't crowd the basic ones. */
@Composable
internal fun CollapsibleSection(
    title: String,
    summary: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    var open by rememberSaveable(title) { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "sectionChevron")
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(scheme.surfaceContainer)
            .border(1.dp, scheme.outlineVariant.copy(alpha = 0.5f), shape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { open = !open }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, color = scheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                Text(summary, color = scheme.onSurfaceVariant, fontSize = 12.sp, maxLines = 1)
            }
            Icon(
                imageVector = Icons.Filled.KeyboardArrowDown,
                contentDescription = if (open) tr("Collapse") else tr("Expand"),
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.rotate(turn),
            )
        }
        AnimatedVisibility(visible = open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) { content() }
        }
    }
}

/** ImageToolbox's presets: percentages of the photo, Telegram's sticker size, and aspect ratios. */
@Composable
internal fun ResizePresets(s: PhotoToolSettings, source: PixelSize?, onSettings: OnSettings) {
    SectionLabel(tr("Presets"))
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(PercentPresets) { p ->
            val selected = !s.telegram && s.aspectRatio == 0f && s.percentUnit && s.lockAspect && s.width == p
            OptionChip("$p%", selected = selected) {
                onSettings { it.copy(percentUnit = true, width = p, height = p, lockAspect = true, telegram = false, aspectRatio = 0f) }
            }
        }
        item {
            OptionChip("Telegram", selected = s.telegram) {
                onSettings { it.copy(telegram = !it.telegram, aspectRatio = 0f) }
            }
        }
        items(AspectPresets) { preset ->
            OptionChip(preset.label, selected = !s.telegram && s.aspectRatio == preset.ratio) {
                onSettings {
                    // An aspect ratio would stretch the photo with Explicit; it crops (or, fitted, pads) instead.
                    val type = when (it.type) {
                        ResizeType.Explicit, ResizeType.Flexible -> if (it.aspectFit) ResizeType.Fit else ResizeType.Crop
                        else -> it.type
                    }
                    it.copy(aspectRatio = preset.ratio, telegram = false, resizeType = type.ordinal)
                }
            }
        }
    }
    if (s.telegram || s.aspectRatio > 0f) {
        val target = source?.let { s.bySizeResult(it) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            val name = if (s.telegram) "Telegram" else AspectPresets.firstOrNull { it.ratio == s.aspectRatio }?.label.orEmpty()
            Text(
                text = if (target != null) "$name · ${target.width} × ${target.height} px" else name,
                color = MaterialTheme.colorScheme.onSurface,
                fontSize = 13.sp,
                modifier = Modifier.weight(1f),
            )
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable(role = Role.Button) { onSettings { it.copy(telegram = false, aspectRatio = 0f) } },
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Close, contentDescription = tr("Clear preset"), modifier = Modifier.size(16.dp))
            }
        }
        if (s.telegram) Hint(tr("Saved as a lossless PNG, 512 px on the longer side."))
        if (s.aspectRatio > 0f) {
            SwitchRow(
                title = tr("Fit to bounds"),
                subtitle = tr("Keep the whole photo and fill the space around it, instead of cropping."),
                checked = s.aspectFit,
            ) { fit ->
                onSettings {
                    val type = when (it.type) {
                        ResizeType.Crop, ResizeType.Fit -> if (fit) ResizeType.Fit else ResizeType.Crop
                        else -> it.type
                    }
                    it.copy(aspectFit = fit, resizeType = type.ordinal)
                }
            }
        }
    }
}

/** ImageToolbox's ResizeTypeSelector: Explicit / Flexible / Crop / Fit and each one's options. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ResizeTypeSection(s: PhotoToolSettings, onSettings: OnSettings) {
    CollapsibleSection(title = tr("Resize type"), summary = s.type.label) {
        if (s.telegram) {
            Hint(tr("The Telegram preset always resizes Flexible."))
            return@CollapsibleSection
        }
        PanelSegmentedTabs(
            labels = ResizeType.entries.map { it.label },
            selectedIndex = s.type.ordinal,
            onSelected = { i ->
                // Every type but Explicit keeps or fills the proportions itself, so both sides are typed.
                onSettings { it.copy(resizeType = i, lockAspect = if (i == ResizeType.Explicit.ordinal) it.lockAspect else false) }
            },
        )
        Hint(s.type.description)
        when (s.type) {
            ResizeType.Explicit -> Unit
            ResizeType.Flexible -> {
                SectionLabel(tr("Resize by"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ResizeAnchor.entries.forEach { anchor ->
                        OptionChip(anchor.label, selected = s.anchor == anchor) { onSettings { it.copy(resizeAnchor = anchor.ordinal) } }
                    }
                }
            }
            ResizeType.Crop, ResizeType.Fit -> {
                SectionLabel(tr("Position"))
                PositionGrid(s.position) { p -> onSettings { it.copy(canvasPosition = p.ordinal) } }
                if (s.type == ResizeType.Crop) {
                    SwitchRow(
                        title = tr("Upscale to fill the canvas"),
                        subtitle = tr("Enlarge a photo smaller than the canvas so it covers it."),
                        checked = s.upscaleToFit,
                    ) { on -> onSettings { it.copy(upscaleToFit = on) } }
                }
                SwitchRow(
                    title = tr("Blurred background"),
                    subtitle = tr("Fill the empty space with a blurred copy of the photo."),
                    checked = s.canvasBlurred,
                ) { on -> onSettings { it.copy(canvasBlurred = on) } }
                if (s.canvasBlurred) {
                    ToolSlider(
                        label = tr("Blur radius"),
                        value = s.blurRadius,
                        range = CanvasBlurRange,
                        onValue = { v -> onSettings { it.copy(blurRadius = v) } },
                    )
                } else {
                    SectionLabel(tr("Background color"))
                    CanvasColorRow(s.canvasColor) { c -> onSettings { it.copy(canvasColor = c) } }
                }
            }
        }
    }
}

/** ImageToolbox's scale modes and colour spaces, in one folded section. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScaleModeSection(s: PhotoToolSettings, onSettings: OnSettings) {
    val usesSpace = s.scale != ScaleMode.Base && s.scale != ScaleMode.Nearest
    val summary = if (usesSpace) "${s.scale.displayLabel} · ${s.space.label}" else s.scale.displayLabel
    CollapsibleSection(title = tr("Scale mode"), summary = summary) {
        Hint(tr("How pixels are blended when the size changes. Sharper modes keep more detail; softer ones avoid halos."))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            ScaleMode.entries.forEach { mode ->
                OptionChip(mode.displayLabel, selected = s.scale == mode) { onSettings { it.copy(scaleMode = mode.ordinal) } }
            }
        }
        if (usesSpace) {
            SectionLabel(tr("Color space"))
            Hint(tr("Where the blending happens. Linear keeps bright detail from darkening; LAB and Oklab keep colors clean."))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ScaleColorSpace.entries.forEach { space ->
                    OptionChip(space.label, selected = s.space == space) { onSettings { it.copy(colorSpace = space.ordinal) } }
                }
            }
        }
    }
}

private val ScaleMode.displayLabel: String get() = if (this == ScaleMode.Base) tr("Basic") else label

/**
 * The encoder options of a WEBP result: ImageToolbox's "true lossless". Its chroma subsampling and
 * screen content coding belong to AVIF/HEIF encoders this app can't run (see [PhotoFormat]).
 */
@Composable
internal fun LosslessWebpRow(s: PhotoToolSettings, onSettings: OnSettings) {
    SwitchRow(
        title = tr("True lossless"),
        subtitle = tr("Lossless WEBP: every pixel kept exactly, so the file is larger."),
        checked = s.trueLossless,
    ) { on -> onSettings { it.copy(trueLossless = on) } }
}

@Composable
internal fun SwitchRow(title: String, subtitle: String, checked: Boolean, onChecked: (Boolean) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().clickable(role = Role.Switch) { onChecked(!checked) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, color = scheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = scheme.onSurfaceVariant, fontSize = 12.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChecked,
            colors = SwitchDefaults.colors(checkedTrackColor = ToolAccent, checkedThumbColor = Color.White),
        )
    }
}

/** The nine canvas positions as a 3 × 3 pad, the chosen cell filled. */
@Composable
private fun PositionGrid(selected: CanvasPosition, onSelect: (CanvasPosition) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .background(scheme.surfaceVariant)
            .padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        CanvasPosition.entries.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                row.forEach { p ->
                    val on = p == selected
                    Box(
                        modifier = Modifier
                            .size(width = 44.dp, height = 32.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (on) ToolAccent else scheme.surface)
                            .clickable(role = Role.RadioButton) { onSelect(p) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (on) Color.White else scheme.onSurfaceVariant.copy(alpha = 0.5f)),
                        )
                    }
                }
            }
        }
    }
}

/** Transparent, then a few plain canvas colours. */
private val CanvasColors: List<Int> = listOf(
    0x00000000, 0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0xFFF2F2F2.toInt(), 0xFFFFE4E1.toInt(),
    0xFFE3F2FD.toInt(), 0xFFE8F5E9.toInt(), 0xFFFFF8E1.toInt(), 0xFF8B5CF6.toInt(),
)

@Composable
private fun CanvasColorRow(selected: Int, onSelect: (Int) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(CanvasColors) { argb ->
            val on = argb == selected
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(if (argb == 0) scheme.surface else Color(argb))
                    .border(if (on) 3.dp else 1.dp, if (on) ToolAccent else scheme.outlineVariant, CircleShape)
                    .clickable(role = Role.RadioButton) { onSelect(argb) },
                contentAlignment = Alignment.Center,
            ) {
                if (argb == 0) {
                    // Transparent: a diagonal slash, as colour pickers draw "none".
                    Box(Modifier.size(width = 2.dp, height = 26.dp).rotate(45f).background(scheme.error))
                }
            }
        }
    }
}
