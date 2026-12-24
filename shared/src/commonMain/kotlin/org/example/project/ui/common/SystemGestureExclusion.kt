package org.example.project.ui.common

import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect

/**
 * Keeps the system's edge gestures (Android's back swipe) off [rects], given in this element's own
 * coordinates, so a drag that starts on a handle near the screen's edge reaches the handle. iOS has
 * no such gesture inside an app's content, so there it changes nothing.
 */
internal expect fun Modifier.excludeSystemGestures(rects: List<Rect>): Modifier
