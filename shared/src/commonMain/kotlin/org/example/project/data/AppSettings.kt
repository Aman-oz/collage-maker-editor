package org.example.project.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.example.project.data.billing.PremiumPack
import org.example.project.i18n.AppLocale
import org.example.project.ui.language.SupportedLanguages
import org.example.project.ui.language.deviceLanguageTag
import org.example.project.ui.language.resolveDefaultLanguageCode

/** Which color scheme the app uses. [System] follows the device's dark mode setting. */
enum class ThemeMode { System, Light, Dark }

/**
 * App-wide user preferences, persisted in a [KeyValueStore]. A Koin singleton, so the theme set on
 * the settings screen reaches [org.example.project.App] immediately through [themeMode].
 */
class AppSettings(private val store: KeyValueStore) {

    private val _themeMode = MutableStateFlow(
        store.getString(KeyThemeMode)?.let { name -> ThemeMode.entries.firstOrNull { it.name == name } }
            ?: ThemeMode.System,
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        store.putString(KeyThemeMode, mode.name)
        _themeMode.value = mode
    }

    private val _isPremium = MutableStateFlow(store.getString(KeyPremium).toBoolean())

    /**
     * Whether the user has an active premium subscription. Nothing sets this until billing is
     * wired up; the purchase / restore flow should call [setPremium] with the store's answer.
     */
    val isPremium: StateFlow<Boolean> = _isPremium.asStateFlow()

    fun setPremium(premium: Boolean) {
        store.putString(KeyPremium, premium.toString())
        _isPremium.value = premium
    }

    private val _unlockedPacks = MutableStateFlow(
        store.getString(KeyUnlockedPacks).orEmpty().split(',').mapNotNull { name -> PremiumPack.entries.firstOrNull { it.name == name } }.toSet(),
    )

    /**
     * The categories unlocked on their own by a pack plan, beside [isPremium]; written, like it, only
     * from the store's answer by `AppBillingWrapper`.
     */
    val unlockedPacks: StateFlow<Set<PremiumPack>> = _unlockedPacks.asStateFlow()

    fun setUnlockedPacks(packs: Set<PremiumPack>) {
        store.putString(KeyUnlockedPacks, packs.joinToString(",") { it.name })
        _unlockedPacks.value = packs
    }

    /** Whether [pack]'s premium items are the user's: by the full subscription or by that pack's own. */
    fun hasUnlocked(pack: PremiumPack): Boolean = isPremium.value || pack in unlockedPacks.value

    /**
     * Language code picked on the language screen, or `null` if the user never picked one. Setting
     * it switches the whole app to that language at once, through [AppLocale].
     */
    var languageCode: String?
        get() = store.getString(KeyLanguageCode)
        set(value) {
            if (value != null) {
                store.putString(KeyLanguageCode, value)
                AppLocale.code = value
            }
        }

    init {
        // Before anything is shown: the saved language, or on a first run the device's own language
        // when the app has it (English otherwise), so the language screen itself is already in it.
        AppLocale.code = languageCode?.takeIf { code -> SupportedLanguages.any { it.code == code } }
            ?: resolveDefaultLanguageCode(deviceLanguageTag())
    }

    /**
     * Whether the first-run flow (language → onboarding) has been finished. Until it is, every
     * launch goes from Splash to the language picker again rather than to Home.
     */
    var hasCompletedOnboarding: Boolean
        get() = store.getString(KeyOnboardingCompleted).toBoolean()
        set(value) = store.putString(KeyOnboardingCompleted, value.toString())

    /**
     * When the launch-flow limited-time offer was first shown (epoch millis), or `null` if it never
     * was. Its countdown runs from here, so it keeps ticking across launches instead of restarting.
     */
    var launchOfferStartedAt: Long?
        get() = store.getString(KeyLaunchOfferStartedAt)?.toLongOrNull()
        set(value) {
            if (value != null) store.putString(KeyLaunchOfferStartedAt, value.toString())
        }

    /**
     * The colour picker's saved colours (ARGB, most recent first), or `null` if the user never
     * changed them, so the picker can show its own starting set until then.
     */
    var savedColors: List<Int>?
        get() = store.getString(KeySavedColors)?.let { saved ->
            saved.split(',').mapNotNull { it.toLongOrNull()?.toInt() }
        }
        set(value) {
            if (value != null) store.putString(KeySavedColors, value.joinToString(",") { (it.toLong() and 0xFFFFFFFFL).toString() })
        }

    /**
     * Whether the push notification permission has been asked for. Home asks once per install; after
     * that the user can turn notifications on in the system settings.
     */
    var pushPermissionAsked: Boolean
        get() = store.getString(KeyPushPermissionAsked).toBoolean()
        set(value) = store.putString(KeyPushPermissionAsked, value.toString())

    /**
     * Whether the user allowed Ai Magic to upload a photo to the background-removal server. Asked
     * once, before the first upload (App Store guideline 5.1.2: say what is sent and get permission).
     */
    var aiUploadAllowed: Boolean
        get() = store.getString(KeyAiUploadAllowed).toBoolean()
        set(value) = store.putString(KeyAiUploadAllowed, value.toString())

    /**
     * The Shop's bundled packs (Filter and Overlay, which ship with the app) the user has "downloaded",
     * as `<tab>/<pack id>`: those show Use from then on, the rest Download.
     */
    var addedBundledPacks: Set<String>
        get() = store.getString(KeyAddedBundledPacks)?.split('\n')?.filter { it.isNotEmpty() }?.toSet().orEmpty()
        set(value) = store.putString(KeyAddedBundledPacks, value.joinToString("\n"))

    private companion object {
        const val KeyAddedBundledPacks = "shop_added_bundled_packs"
        const val KeyThemeMode = "theme_mode"
        const val KeyLanguageCode = "language_code"
        const val KeyPremium = "is_premium"
        const val KeyUnlockedPacks = "unlocked_packs"
        const val KeyOnboardingCompleted = "onboarding_completed"
        const val KeyLaunchOfferStartedAt = "launch_offer_started_at"
        const val KeySavedColors = "saved_colors"
        const val KeyPushPermissionAsked = "push_permission_asked"
        const val KeyAiUploadAllowed = "ai_upload_allowed"
    }
}
