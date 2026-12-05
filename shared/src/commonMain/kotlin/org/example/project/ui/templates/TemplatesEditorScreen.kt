package org.example.project.ui.templates

import org.example.project.ui.premium.ProOfferFeature
import org.example.project.i18n.tr
import org.example.project.ui.common.TopBarButtonSize
import org.example.project.ui.common.LoadingOverlay
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import org.example.project.ui.common.isSideBySideEditor
import org.example.project.ui.common.EditorSidePanelWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Image
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.vinceglb.filekit.dialogs.FileKitType
import io.github.vinceglb.filekit.dialogs.compose.rememberFilePickerLauncher
import io.github.vinceglb.filekit.path
import kotlinx.coroutines.delay
import org.example.project.ui.common.GlassButtonStyle
import org.example.project.ui.common.GlassTopBarButton
import org.example.project.ui.common.NetworkImage
import org.example.project.ui.common.navSharedElement
import org.example.project.ui.common.rememberSpringBounce
import org.example.project.ui.common.PreventScreenCapture
import org.example.project.ui.common.ProFeatureBar
import org.example.project.ui.common.springBounce
import org.example.project.ui.common.templateFrameKey
import org.example.project.ui.common.topBar
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import org.example.project.data.billing.PremiumPack

@Composable
fun TemplatesEditorScreen(
    frame: TemplateFrame,
    onBack: () -> Unit,
    onDone: () -> Unit,
    onPremium: () -> Unit,
    modifier: Modifier = Modifier,
    // The Frames flow reuses this editor under its own name.
    title: String = tr("Templates"),
    // The category whose pack unlocks this frame without the full subscription.
    premiumPack: PremiumPack = PremiumPack.Templates,
    // Where the premium banner's offer opens its hero: Home's Templates and Frames share this screen.
    proOfferFeature: ProOfferFeature = ProOfferFeature.Templates,
    viewModel: TemplatesEditorViewModel = koinViewModel { parametersOf(frame, premiumPack) },
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val isSubscribed by viewModel.isSubscribed.collectAsStateWithLifecycle()
    var pendingSlotIndex by remember { mutableStateOf<Int?>(null) }
    // The slot outlined on the canvas and the target of "Add Image" / "Change Image": the first
    // one to begin with, then wherever the ViewModel moves it as slots fill or the user taps; null
    // after the user taps it off.
    val selectedSlotIndex = (uiState as? TemplatesEditorUiState.Ready)?.selectedSlotIndex
    var toastMessage by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { viewModel.messages.collect { toastMessage = it } }

    val picker = rememberFilePickerLauncher(type = FileKitType.Image) { file ->
        val slot = pendingSlotIndex
        if (file != null && slot != null) viewModel.setSlotImage(slot, file.path)
        pendingSlotIndex = null
    }
    fun pickInto(slotIndex: Int) {
        pendingSlotIndex = slotIndex
        picker.launch()
    }

    val topBar = @Composable {
        EditorTopBar(
            title = title,
            onBack = onBack,
            // A premium template or frame can be tried by anyone, but using it takes a subscription.
            onDone = {
                if (viewModel.needsPremium) onPremium() else if (viewModel.applyTemplate()) onDone()
            },
        )
    }
    val stage = @Composable { stageModifier: Modifier ->
        Box(
            modifier = stageModifier
                // A tap that no slot took (the frame's artwork, or the space around the template)
                // clears the selection; slots consume their own taps.
                .pointerInput(Unit) { detectTapGestures { viewModel.selectSlot(null) } },
            contentAlignment = Alignment.Center,
        ) {
            when (val state = uiState) {
                TemplatesEditorUiState.Loading -> FramePlaceholder(frame)

                is TemplatesEditorUiState.Ready -> TemplatePreview(
                    frame = frame,
                    state = state,
                    selectedSlotIndex = selectedSlotIndex,
                    onSlotTap = { index ->
                        if (index !in state.images) {
                            // An empty slot's "+" goes straight to filling it.
                            viewModel.selectSlot(index)
                            pickInto(index)
                        } else {
                            // A filled one toggles: selected for "Change Image" (or a double tap
                            // to replace), and a second tap takes the selection off again.
                            viewModel.selectSlot(if (state.selectedSlotIndex == index) null else index)
                        }
                    },
                    onSlotDoubleTap = { index ->
                        viewModel.selectSlot(index)
                        pickInto(index)
                    },
                    onSlotTransform = viewModel::transformSlot,
                )

                is TemplatesEditorUiState.Error -> Text(
                    text = state.message,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(24.dp),
                )
            }
        }
    }
    // The PRO bar, the hint and the two buttons: under the frame, or at the foot of the side column.
    val controls = @Composable {
        ProFeatureBar(visible = frame.isPremium && !isSubscribed, feature = proOfferFeature, pack = premiumPack)
        PreventScreenCapture(enabled = frame.isPremium && !isSubscribed)

        Text(
            text = tr("Tap a photo to select it, double tap to replace it, pinch to zoom"),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )

        val selectedHasImage = selectedSlotIndex?.let { index ->
            (uiState as? TemplatesEditorUiState.Ready)?.images?.containsKey(index)
        } == true
        BottomActions(
            enabled = uiState is TemplatesEditorUiState.Ready,
            imageLabel = if (selectedHasImage) tr("Change Image") else tr("Add Image"),
            // Fills the selected slot, or replaces its photo once it has one. With nothing
            // selected it carries on with the first empty slot (selecting it, so the selection
            // then moves on from there); with none left, it says how to pick a photo to replace.
            onImageAction = {
                val target = selectedSlotIndex ?: viewModel.firstEmptySlotIndex()
                if (target == null) {
                    toastMessage = tr("Tap a photo to select it, double tap to replace it, pinch to zoom")
                } else {
                    viewModel.selectSlot(target)
                    pickInto(target)
                }
            },
            onChangeFrame = onBack,
            modifier = Modifier.padding(16.dp),
        )
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding(),
    ) {
        if (isSideBySideEditor(maxWidth, maxHeight)) {
            // A phone on its side: the frame on the left at full height; the top bar at the top of a
            // column on the right and the controls at its foot, as in the other editors.
            Row(modifier = Modifier.fillMaxSize()) {
                stage(Modifier.weight(1f).fillMaxHeight().padding(12.dp))
                Box(modifier = Modifier.width(EditorSidePanelWidth).fillMaxHeight()) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        topBar()
                        Spacer(modifier = Modifier.weight(1f))
                        controls()
                    }
                    EditorToast(
                        message = toastMessage,
                        onDismissed = { toastMessage = null },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                topBar()
                stage(Modifier.fillMaxWidth().weight(1f))
                controls()
            }
            EditorToast(
                message = toastMessage,
                onDismissed = { toastMessage = null },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

/**
 * The template canvas in three layers: the slot photos at the back, the decorative frame over them
 * (its transparent windows reveal the photos, and it has no pointer input so touches fall through to
 * the slots), and the selected slot's outline on top so the frame can't hide it.
 */
@Composable
private fun TemplatePreview(
    frame: TemplateFrame,
    state: TemplatesEditorUiState.Ready,
    selectedSlotIndex: Int?,
    onSlotTap: (Int) -> Unit,
    onSlotDoubleTap: (Int) -> Unit,
    onSlotTransform: (index: Int, panX: Float, panY: Float, zoom: Float, slotWidth: Float, slotHeight: Float) -> Unit,
) {
    val frameImage = state.frameImage
    val aspect = frameImage.width.toFloat() / frameImage.height.toFloat()
    val slots = remember(frame, frameImage) {
        frame.normalizedSlots(frameImage.width.toFloat(), frameImage.height.toFloat())
    }

    BoxWithConstraints(
        modifier = Modifier
            // No fillMaxWidth: that pins the width, so a tall frame would overflow the space between
            // the top bar and the bottom actions. Alone, aspectRatio fits whichever dimension binds.
            .aspectRatio(aspect)
            .navSharedElement(templateFrameKey(frame.id)),
    ) {
        val totalW = maxWidth
        val totalH = maxHeight
        fun Modifier.slotBounds(slot: NormalizedSlot): Modifier = this
            .offset(x = totalW * slot.left, y = totalH * slot.top)
            .size(width = totalW * slot.width, height = totalH * slot.height)
            .rotate(slot.rotation)

        for (slot in slots) {
            SlotPhoto(
                image = state.images[slot.index],
                transform = state.transforms[slot.index] ?: SlotTransform(),
                onTap = { onSlotTap(slot.index) },
                onDoubleTap = { onSlotDoubleTap(slot.index) },
                onTransform = { panX, panY, zoom, w, h -> onSlotTransform(slot.index, panX, panY, zoom, w, h) },
                modifier = Modifier.slotBounds(slot),
            )
        }

        Image(
            bitmap = frameImage,
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier.fillMaxSize(),
        )

        slots.firstOrNull { it.index == selectedSlotIndex }?.let { slot ->
            Box(modifier = Modifier.slotBounds(slot).border(2.dp, MaterialTheme.colorScheme.primary))
        }
    }
}

/** One slot's photo (or its empty "+" placeholder), with tap, double-tap and pinch/pan handling. */
@Composable
private fun SlotPhoto(
    image: ImageBitmap?,
    transform: SlotTransform,
    onTap: () -> Unit,
    onDoubleTap: () -> Unit,
    onTransform: (panX: Float, panY: Float, zoom: Float, slotWidth: Float, slotHeight: Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    // The pointerInput blocks outlive recompositions, so read the latest callbacks through state.
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnDoubleTap by rememberUpdatedState(onDoubleTap)
    val currentOnTransform by rememberUpdatedState(onTransform)
    Box(
        modifier = modifier
            .clip(RectangleShape)
            .pointerInput(Unit) {
                detectTapGestures(onTap = { currentOnTap() }, onDoubleTap = { currentOnDoubleTap() })
            }
            .pointerInput(Unit) {
                // Pan arrives in the slot's own (rotated) coordinates, matching SlotTransform's offsets.
                detectTransformGestures { _, pan, zoom, _ ->
                    currentOnTransform(pan.x, pan.y, zoom, size.width.toFloat(), size.height.toFloat())
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = tr("Template photo"),
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = transform.scale
                        scaleY = transform.scale
                        translationX = transform.offsetX * size.width
                        translationY = transform.offsetY * size.height
                    },
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.28f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Add, contentDescription = tr("Add photo"), tint = Color.White, modifier = Modifier.size(26.dp))
            }
        }
    }
}

@Composable
private fun FramePlaceholder(frame: TemplateFrame) {
    // Shows the grid thumbnail (already in the image cache) while the full-size frame downloads, so
    // the shared-element transition from the Templates grid lands on the same picture.
    Box(
        modifier = Modifier
            .aspectRatio(frame.layout.aspectRatio)
            .navSharedElement(templateFrameKey(frame.id))
            .clip(RoundedCornerShape(4.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        NetworkImage(
            url = frame.thumbnailUrl,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        LoadingOverlay(message = tr("Loading… Please wait!"))
    }
}

@Composable
private fun EditorTopBar(title: String, onBack: () -> Unit, onDone: () -> Unit) {
    // Centered on the screen like ToolTopBar, with room reserved for the buttons on either side.
    Box(modifier = Modifier.topBar(), contentAlignment = Alignment.Center) {
        GlassTopBarButton(
            icon = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
            contentDescription = tr("Back"),
            onClick = onBack,
            contentColor = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.align(Alignment.CenterStart),
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = TopBarButtonSize + 16.dp),
        )
        // The primary glass ✓ every other editor uses for Done.
        GlassTopBarButton(
            icon = Icons.Filled.Check,
            contentDescription = tr("Done"),
            onClick = onDone,
            style = GlassButtonStyle.Primary,
            modifier = Modifier.align(Alignment.CenterEnd),
        )
    }
}

@Composable
private fun BottomActions(
    enabled: Boolean,
    imageLabel: String,
    onImageAction: () -> Unit,
    onChangeFrame: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Buttons' default 24dp side padding leaves too little room for icon + label on narrow phones.
    val contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
    Row(modifier = modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val imageBounce = rememberSpringBounce()
        Button(
            onClick = onImageAction,
            interactionSource = imageBounce.interactionSource,
            enabled = enabled,
            modifier = Modifier.springBounce(imageBounce).weight(1f),
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            contentPadding = contentPadding,
        ) {
            Icon(Icons.Filled.Image, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text(
                imageLabel,
                modifier = Modifier.padding(vertical = 6.dp),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        val frameBounce = rememberSpringBounce()
        Button(
            onClick = onChangeFrame,
            interactionSource = frameBounce.interactionSource,
            modifier = Modifier.springBounce(frameBounce).weight(1f),
            shape = RoundedCornerShape(50),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
            contentPadding = contentPadding,
        ) {
            Icon(Icons.Filled.GridView, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text(
                tr("Change Frame"),
                modifier = Modifier.padding(vertical = 6.dp),
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun EditorToast(message: String?, onDismissed: () -> Unit, modifier: Modifier = Modifier) {
    LaunchedEffect(message) {
        if (message != null) {
            delay(2200)
            onDismissed()
        }
    }
    AnimatedVisibility(visible = message != null, enter = fadeIn(), exit = fadeOut(), modifier = modifier.padding(bottom = 96.dp, start = 24.dp, end = 24.dp)) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.85f))
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Text(message.orEmpty(), style = MaterialTheme.typography.bodyMedium, color = Color.White, textAlign = TextAlign.Center)
        }
    }
}
