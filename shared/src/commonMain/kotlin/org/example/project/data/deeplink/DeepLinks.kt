package org.example.project.data.deeplink

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.example.project.ui.templates.TemplateCategory

/**
 * A deep link waiting to be acted on once the app has reached a usable screen.
 *
 * Mirrors [org.example.project.data.reminders.ReminderTaps]: the platforms set it (iOS from a
 * Universal Link in `iOSApp`, Android could do the same from an intent), and [AppNavDisplay] reads
 * it and pushes the matching destination once the cold-start flow is past.
 */
sealed interface DeepLinkTarget {
    /** Open the Templates browser on a specific server subcategory (e.g. a festive collection). */
    data class Templates(val category: TemplateCategory) : DeepLinkTarget

    /** Open the Frames browser on a specific server subcategory (e.g. the Holiday frames). */
    data class Frames(val category: TemplateCategory) : DeepLinkTarget
}

/** The pending deep link, until the app has acted on it. */
object DeepLinks {
    private val _pending = MutableStateFlow<DeepLinkTarget?>(null)
    val pending: StateFlow<DeepLinkTarget?> = _pending.asStateFlow()

    /**
     * Called by the platforms with a Universal Link path, e.g. `/e/christmas`. Unknown paths are
     * ignored so an old or mistyped link simply opens the app without crashing.
     */
    fun receive(path: String?) {
        resolveDeepLink(path)?.let { _pending.value = it }
    }

    fun consume() {
        _pending.value = null
    }
}

/**
 * Maps a Universal Link path to a [DeepLinkTarget]. The ids are the server's Templates subcategory
 * ids (from the central-data `subcategories` endpoint), so [DeepLinkTarget.Templates] loads that
 * category's templates directly.
 */
internal fun resolveDeepLink(path: String?): DeepLinkTarget? {
    val slug = path?.trim('/')?.substringAfterLast('/')?.lowercase() ?: return null
    return when (slug) {
        // Templates subcategories (server ids).
        "christmas" ->
            DeepLinkTarget.Templates(TemplateCategory(id = "6b167aaedb7350380762ecef", name = "Christmas"))
        "new-year", "newyear" ->
            DeepLinkTarget.Templates(TemplateCategory(id = "6b167ab0db7350380762ed9c", name = "New Year"))
        // Frames subcategories (server ids). "Holidays" is a Frames category pill, so it opens the
        // Frames browser straight onto that category.
        "holiday", "holidays" ->
            DeepLinkTarget.Frames(TemplateCategory(id = "6b2d58b0094e020f58cfc966", name = "Holidays"))
        else -> null
    }
}
