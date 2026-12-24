package org.example.project.ui.phototools

import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.example.project.i18n.tr
import org.example.project.ui.common.rememberSpringBounce
import org.example.project.ui.common.springBounce
import org.example.project.ui.home.HomeRowHeader
import org.example.project.ui.home.HomeTool
import org.example.project.ui.home.HomeToolsCard
import org.example.project.ui.preview.ThemePreviews
import org.example.project.ui.templates.TemplatesTopBar
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import photocollagemaker.shared.generated.resources.Res
import photocollagemaker.shared.generated.resources.ic_tool_compress
import photocollagemaker.shared.generated.resources.ic_tool_convert
import photocollagemaker.shared.generated.resources.ic_tool_resize
import photocollagemaker.shared.generated.resources.ic_tool_split

/** Each tool's colour: the one its icon is drawn in, and the pastel circle behind it. */
internal val PhotoTool.accent: Color
    get() = when (this) {
        PhotoTool.Resize -> Color(0xFFF87314)
        PhotoTool.Compress -> Color(0xFF005BBF)
        PhotoTool.Convert -> Color(0xFF8B5CF6)
        PhotoTool.Split -> Color(0xFF0DC71A)
    }

internal val PhotoTool.icon: DrawableResource
    get() = when (this) {
        PhotoTool.Resize -> Res.drawable.ic_tool_resize
        PhotoTool.Compress -> Res.drawable.ic_tool_compress
        PhotoTool.Convert -> Res.drawable.ic_tool_convert
        PhotoTool.Split -> Res.drawable.ic_tool_split
    }

/**
 * Home's "Photo Tools" row, under the tools card: a header with See all, then a card like the
 * tools card above it whose tools sit on pastel circles of their own colours.
 */
@Composable
internal fun HomePhotoToolsSection(
    scale: Float,
    onSeeAll: () -> Unit,
    onOpenTool: (PhotoTool) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(top = 20.dp)) {
        HomeRowHeader(title = tr("Photo Tools"), scale = scale, onViewAll = onSeeAll, actionLabel = tr("See all"))
        HomeToolsCard(
            scale = scale,
            tools = PhotoTool.entries.map { tool ->
                HomeTool(tool.title, tool.icon, { onOpenTool(tool) }, accent = tool.accent)
            },
        )
    }
}

/** A tool's pastel circle with its icon, as on Home; on the dark theme a deep wash of its colour. */
@Composable
internal fun PhotoToolBadge(tool: PhotoTool, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val isLight = scheme.background.luminance() > 0.5f
    val fill = if (isLight) lerp(tool.accent, Color.White, 0.85f) else lerp(scheme.surface, tool.accent, 0.24f)
    val border = if (isLight) lerp(tool.accent, Color.White, 0.7f) else lerp(scheme.surface, tool.accent, 0.4f)
    Box(
        modifier = modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(fill)
            .border(1.dp, border, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Image(painter = painterResource(tool.icon), contentDescription = null, modifier = Modifier.size(28.dp))
    }
}

/** Home's "See all" for Photo Tools: every tool with a line on what it does. */
@Composable
fun PhotoToolsScreen(
    onBack: () -> Unit,
    onOpenTool: (PhotoTool) -> Unit,
    onOpenPremium: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding(),
    ) {
        TemplatesTopBar(title = tr("Photo Tools"), onBack = onBack, onGoPro = onOpenPremium)
        LazyVerticalGrid(
            // One column on a phone; two side by side on a tablet or a phone on its side.
            columns = GridCells.Adaptive(340.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(PhotoTool.entries) { tool ->
                PhotoToolRow(tool = tool, onClick = { onOpenTool(tool) })
            }
        }
    }
}

@Composable
private fun PhotoToolRow(tool: PhotoTool, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    val bounce = rememberSpringBounce()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .springBounce(bounce)
            .clip(shape)
            .background(scheme.surface)
            .border(1.dp, scheme.outlineVariant, shape)
            .clickable(
                interactionSource = bounce.interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        PhotoToolBadge(tool)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = tool.title,
                color = scheme.onSurface,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(
                text = tool.description,
                color = scheme.onSurfaceVariant,
                fontSize = 13.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = scheme.onSurfaceVariant,
        )
    }
}

@Preview
@Composable
private fun PhotoToolsScreenPreview() {
    ThemePreviews { PhotoToolsScreen(onBack = {}, onOpenTool = {}, onOpenPremium = {}) }
}
