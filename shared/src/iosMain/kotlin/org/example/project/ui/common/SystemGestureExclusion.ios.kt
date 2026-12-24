package org.example.project.ui.common

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect

internal actual fun Modifier.excludeSystemGestures(rects: List<Rect>): Modifier = this
