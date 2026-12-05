package org.example.project.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.fletchmckee.liquid.liquid
import org.example.project.ui.theme.Brand
import io.github.fletchmckee.liquid.LiquidState

/** Height every screen's top bar uses, so the title and buttons sit at the same spot app-wide. */
internal val TopBarHeight = 56.dp

/** Side padding of every top bar. */
internal val TopBarHorizontalPadding = 16.dp

/** Diameter of the circular top-bar buttons (glass back/close/done, and undo/redo beside them). */
internal val TopBarButtonSize = 40.dp

/** The premium crown in a top bar (Home, Templates, Frames): one size wherever it appears. */
internal val TopBarPremiumIconSize = 28.dp

/**
 * Room a centered top-bar title leaves on each side for the widest trailing group, undo + redo +
 * Done (three [TopBarButtonSize] buttons, 8dp apart), plus a gap — so the title stays centered on
 * the screen and ellipsizes before it reaches the buttons.
 */
internal val UndoRedoDoneWidth = TopBarButtonSize * 3 + 16.dp + 8.dp

/** The standard top-bar frame: full width, [TopBarHeight] tall, [TopBarHorizontalPadding] sides. */
internal fun Modifier.topBar(): Modifier =
    fillMaxWidth().height(TopBarHeight).padding(horizontal = TopBarHorizontalPadding)

/**
 * The Liquid Glass of the small circular buttons (back / close), tuned like the Home bar's
 * selection bubble. A strong lens warps the backdrop near the rim into twisted grey swirls, frost
 * blurs the transparent pixels outside the circle into the rim as a grey shadow, and dispersion
 * and Liquid's own edge light add a grey fringe. So: a gentle lens, no frost, no dispersion and
 * little edge light; the rim comes from the buttons' borders instead.
 */
internal fun Modifier.calmGlassCircle(liquidState: LiquidState, tint: Color): Modifier =
    clip(CircleShape).liquid(liquidState) {
        shape = CircleShape
        frost = 0.dp
        curve = 0.22f
        refraction = 0.14f
        edge = 0.2f
        dispersion = 0f
        saturation = 1.15f
        this.tint = tint
    }

internal enum class GlassButtonStyle {
    /** Clear glass over a faint content-colored wash: back / close. */
    Neutral,

    /** A solid primary disc with the bubble tap effect: done. */
    Primary,
}

/**
 * A circular top-bar button: see-through glass for back/close ([GlassButtonStyle.Neutral]), a solid
 * primary disc for done ([GlassButtonStyle.Primary], see [SolidDoneButton]).
 *
 * The glass is an even, see-through fill of the content colour with a hairline rim, the same idea
 * as the paywall's close button ([org.example.project.ui.premium.GlassChipFill]). It is drawn flat
 * on purpose: a Liquid lens here had only the button's own tint to bend, and bent it into a soft
 * spot in the middle of the button (dark on light screens, light on dark ones).
 */
@Composable
internal fun GlassTopBarButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    style: GlassButtonStyle = GlassButtonStyle.Neutral,
    enabled: Boolean = true,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    // The brand violet rather than `colorScheme.primary`: the dark scheme's primary is a pastel
    // lavender, which would wash every Done button out on dark screens.
    accentColor: Color = Brand,
    onAccentColor: Color = Color.White,
) {
    if (style == GlassButtonStyle.Primary) {
        SolidDoneButton(icon, contentDescription, onClick, modifier, enabled, accentColor, onAccentColor)
        return
    }
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    // One even fill, no gradient, so nothing inside the disc can look like a spot or a shadow.
    // Light mode needs a little less: the dark content colour shows more on a white screen.
    val fill = contentColor.copy(alpha = if (isLight) 0.07f else 0.12f)
    val bubble = rememberBubbleClick()

    Box(
        modifier = modifier
            .size(TopBarButtonSize)
            .alpha(if (enabled) 1f else 0.4f)
            .bubbleClick(bubble, contentColor.copy(alpha = 0.6f))
            .clip(CircleShape)
            .background(fill)
            // A white hairline highlight so the rim reads as glass. A white rim is invisible on a
            // white screen, so light mode gets a faint dark outer edge with the highlight inset
            // just inside it.
            .then(
                if (isLight) {
                    Modifier
                        .border(0.75.dp, contentColor.copy(alpha = 0.14f), CircleShape)
                        .padding(0.75.dp)
                        .border(0.75.dp, Color.White.copy(alpha = 0.8f), CircleShape)
                } else {
                    Modifier.border(0.75.dp, Color.White.copy(alpha = 0.22f), CircleShape)
                },
            )
            .clickable(
                interactionSource = bubble.interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = { bubble.tap(onClick) },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = contentColor,
            modifier = Modifier.size(22.dp),
        )
    }
}

/**
 * Done is a flat, solid disc rather than glass so it reads as the screen's one committing action.
 * Being plain, it can take the bubble squish (a `graphicsLayer` scale) that glass can't.
 */
@Composable
internal fun SolidDoneButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = Brand,
    onColor: Color = Color.White,
) {
    val bubble = rememberBubbleClick()
    Box(
        modifier = modifier
            .size(TopBarButtonSize)
            .alpha(if (enabled) 1f else 0.4f)
            .bubbleClick(bubble, color)
            .background(color, CircleShape)
            .clickable(
                interactionSource = bubble.interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = { bubble.tap(onClick) },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = onColor,
            modifier = Modifier.size(22.dp),
        )
    }
}
