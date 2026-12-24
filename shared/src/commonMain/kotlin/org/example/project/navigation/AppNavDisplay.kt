package org.example.project.navigation

import org.example.project.ui.phototools.PhotoTool
import org.example.project.ui.phototools.PhotoToolBatchMax
import org.example.project.ui.phototools.PhotoToolScreen
import org.example.project.ui.phototools.PhotoToolsScreen

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import com.ozi.nextgen.compose.ads_manager.remote_config.model.AdPlacementKeys
import org.example.project.data.ads.AdPoints
import org.example.project.ui.common.BottomNativeAd
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.metadata
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.LocalNavAnimatedContentScope
import androidx.navigation3.ui.NavDisplay
import org.example.project.i18n.tr
import org.example.project.ui.common.LocalNavAnimatedScope
import org.example.project.ui.common.LocalSharedTransitionScope
import org.example.project.ui.bgremover.BackgroundRemoverCropScreen
import org.example.project.ui.bgremover.BackgroundRemoverEditorScreen
import org.example.project.ui.collage.CollageEditorScreen
import org.example.project.ui.editor.EditorScreen
import org.example.project.ui.frames.FramesScreen
import org.example.project.ui.freestyle.FreestyleEditorScreen
import org.example.project.ui.gallery.GalleryScreen
import org.example.project.ui.layouts.LayoutsScreen
import org.example.project.ui.layouteditor.LayoutEditorScreen
import org.example.project.ui.home.HomeScreen
import org.example.project.ui.language.LanguageScreen
import org.example.project.ui.onboarding.OnboardingScreen
import org.example.project.ui.pip.PipEditorScreen
import org.example.project.ui.pip.PipScreen
import org.example.project.ui.premium.PremiumScreen
import org.example.project.ui.premium.LaunchOfferScreen
import org.example.project.ui.premium.LocalOpenProOffer
import org.example.project.ui.premium.ProOfferFeature
import org.example.project.ui.premium.ProOfferScreen
import org.example.project.ui.projects.PreviewScreen
import org.example.project.ui.proeditor.ProEditorScreen
import org.example.project.ui.home.CollageMaxSelection
import org.example.project.ui.home.FreestyleMaxSelection
import org.example.project.ui.save.SaveImageScreen
import org.example.project.ui.setbackground.SetBackgroundScreen
import org.example.project.ui.share.ShareImageScreen
import org.example.project.ui.shop.LocalOpenShop
import org.example.project.data.billing.PremiumPack
import org.example.project.ui.premium.PremiumPackOfferOnLeave
import org.example.project.ui.premium.PremiumPackSheetHost
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import org.example.project.ui.shop.ShopScreen
import org.example.project.ui.shop.ShopTab
import org.example.project.ui.share.ShareSuggestion
import org.example.project.ui.settings.SettingsScreen
import com.ozi.nextgen.compose.ads_kmp.OziAds
import com.ozi.nextgen.compose.ads_manager.navigation.NavScreen
import org.example.project.data.AppSettings
import org.example.project.data.ads.destination
import org.example.project.data.ads.startupState
import org.example.project.ui.splash.SplashScreen
import org.example.project.ui.templates.TemplatesEditorScreen
import org.example.project.ui.templates.TemplatesScreen
import org.koin.compose.koinInject
import org.example.project.data.ads.BackInterstitial
import org.example.project.data.reminders.ReminderFeature
import org.example.project.data.reminders.ReminderTaps
import org.example.project.data.reminders.UsageTracker
import org.example.project.data.deeplink.DeepLinks
import org.example.project.data.deeplink.DeepLinkTarget

/** How long a slide-up screen (gallery, save, paywall, ...) takes to slide up over / down off what is underneath. */
private const val ToolScreenTransitionMillis = 320

/** Slides a screen up from the bottom over whatever is underneath, and back down on pop. */
private fun slideUpMetadata(): Map<String, Any> = metadata {
    // Slide new content up, keeping the old content in place underneath.
    put(NavDisplay.TransitionKey) {
        slideInVertically(
            initialOffsetY = { fullHeight -> fullHeight },
            animationSpec = tween(ToolScreenTransitionMillis),
        ) togetherWith ExitTransition.KeepUntilTransitionsFinished
    }
    // Slide old content down, revealing the content underneath.
    put(NavDisplay.PopTransitionKey) {
        EnterTransition.None togetherWith slideOutVertically(
            targetOffsetY = { fullHeight -> fullHeight },
            animationSpec = tween(ToolScreenTransitionMillis),
        )
    }
    put(NavDisplay.PredictivePopTransitionKey) {
        EnterTransition.None togetherWith slideOutVertically(
            targetOffsetY = { fullHeight -> fullHeight },
            animationSpec = tween(ToolScreenTransitionMillis),
        )
    }
}

/**
 * Single source of truth for navigation: a back stack of [Destination]s rendered by [NavDisplay].
 *
 * Navigating is plain list manipulation — `add` to go forward, `removeLastOrNull` to go back.
 */
@Composable
fun AppNavDisplay(modifier: Modifier = Modifier) {
    val backStack = rememberNavBackStack(navSavedStateConfiguration, Destination.Splash)
    // The tools' search buttons open the Shop through this, rather than every editor passing a
    // lambda down to every tool.
    val openShop: (ShopTab) -> Unit = remember(backStack) { { tab -> backStack.add(Destination.Shop(tab)) } }
    val openProOffer: (PremiumPack?, ProOfferFeature) -> Unit = remember(backStack) {
        { pack, feature -> backStack.add(Destination.ProOffer(pack, feature)) }
    }
    // Every back press (a screen's back / close button, or the system back) leaves through here:
    // the internal_app_interstitial when its pacing allows, then the pop. The pop is skipped if the
    // stack moved on meanwhile.
    val backAds = koinInject<BackInterstitial>()
    val goBack: () -> Unit = remember(backStack, backAds) {
        {
            val from = backStack.lastOrNull()
            backAds.goBack(from as? Destination) { if (backStack.lastOrNull() === from) backStack.removeLastOrNull() }
        }
    }

    // The startup flow (OziAds.navigation, from Remote Config): each startup screen moves on through
    // it, which shows the configured ad first. The finished step is replaced, so Back never
    // returns to it.
    val settings = koinInject<AppSettings>()
    val startupStep: (NavKey, NavScreen) -> Unit = remember(backStack) {
        { current, screen ->
            backStack.add(screen.destination())
            backStack.remove(current)
        }
    }
    /** [current] (one of the flow's own screens) is done: on to the next step. */
    fun nextStartupStep(current: NavKey, screen: NavScreen) {
        OziAds.navigation.next(screen, settings.startupState()) { next -> startupStep(current, next) }
    }
    /** [current] was opened from inside the app: its `ad_on_close`, then back to where it came from. */
    fun closeStartupScreen(current: NavKey, screen: NavScreen) {
        OziAds.navigation.close(screen, settings.startupState()) {
            if (backStack.lastOrNull() === current) backStack.removeLastOrNull()
        }
    }

    // Usage reminders (data/reminders): a feature counts as started the first time its editor is on
    // top, and a reminder tap opens its feature once Home is showing.
    val usage = koinInject<UsageTracker>()
    val top = backStack.lastOrNull()
    val countedStarts = remember(backStack) { mutableListOf<NavKey>() }
    LaunchedEffect(top) {
        countedStarts.retainAll { counted -> backStack.any { it === counted } }
        val feature = ReminderFeature.startedBy(top) ?: return@LaunchedEffect
        if (top != null && countedStarts.none { it === top }) {
            countedStarts += top
            usage.onFeatureStarted(feature)
        }
    }
    val tappedReminder by ReminderTaps.tapped.collectAsState()
    LaunchedEffect(tappedReminder, top) {
        val feature = tappedReminder ?: return@LaunchedEffect
        when (top) {
            is Destination.Home -> {
                ReminderTaps.consume()
                backStack.add(feature.destination())
            }
            // Still on the way in (cold start): wait for Home.
            is Destination.Splash, is Destination.Language, is Destination.Onboarding, is Destination.Premium, is Destination.LaunchOffer -> Unit
            // Already somewhere in the app (often the unfinished editor itself): leave it as it is.
            else -> ReminderTaps.consume()
        }
    }

    // A deep link (iOS Universal Link, set by iOSApp) opens its destination once the cold-start flow
    // is past, like a reminder tap. On a cold start the value is held until Home appears.
    val pendingDeepLink by DeepLinks.pending.collectAsState()
    LaunchedEffect(pendingDeepLink, top) {
        val target = pendingDeepLink ?: return@LaunchedEffect
        when (top) {
            // Still on the way in (cold start): wait until the app proper is showing.
            is Destination.Splash, is Destination.Language, is Destination.Onboarding,
            is Destination.Premium, is Destination.LaunchOffer -> Unit
            else -> {
                DeepLinks.consume()
                when (target) {
                    is DeepLinkTarget.Templates -> backStack.add(Destination.Templates(target.category))
                    is DeepLinkTarget.Frames -> backStack.add(Destination.Frames(target.category))
                }
            }
        }
    }

    // One scope around the whole NavDisplay so an element can morph between two entries (the
    // Projects grid thumbnail into the full-screen Preview, a Templates grid cell into its editor).
    SharedTransitionLayout(modifier = modifier) {
        CompositionLocalProvider(LocalSharedTransitionScope provides this, LocalOpenShop provides openShop, LocalOpenProOffer provides openProOffer) {
            NavDisplay(
                backStack = backStack,
                sharedTransitionScope = this,
                onBack = goBack,
                // `rememberViewModelStoreNavEntryDecorator` scopes ViewModels to their NavEntry, so each
                // destination gets its own ViewModel that is cleared when the entry is popped.
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator<NavKey>(),
                    rememberViewModelStoreNavEntryDecorator(),
                ),
                entryProvider = entryProvider {
                    entry<Destination.Splash> {
                        SplashScreen(onNavigate = { screen -> startupStep(Destination.Splash, screen) })
                    }

                    entry<Destination.Language> { key ->
                        if (key.fromSettings) {
                            LaunchedEffect(Unit) { OziAds.navigation.preloadClose(NavScreen.LANGUAGE, settings.startupState()) }
                        }
                        LanguageScreen(
                            showBack = key.fromSettings,
                            onBack = goBack,
                            bottomAd = {
                                BottomNativeAd(
                                    placementKey = AdPlacementKeys.LANGUAGE_NATIVE,
                                    point = if (key.fromSettings) AdPoints.LANGUAGE_NATIVE_SETTINGS else AdPoints.LANGUAGE_NATIVE_LANGUAGE,
                                    modifier = Modifier.padding(top = 8.dp),
                                )
                            },
                            onDone = {
                                if (key.fromSettings) {
                                    closeStartupScreen(key, NavScreen.LANGUAGE)
                                } else {
                                    nextStartupStep(key, NavScreen.LANGUAGE)
                                }
                            },
                        )
                    }

                    entry<Destination.Onboarding> {
                        OnboardingScreen(onFinish = { nextStartupStep(Destination.Onboarding, NavScreen.ONBOARDING) })
                    }

                    entry<Destination.Home> {
                        WithNavAnimatedScope {
                            HomeScreen(
                                onOpenGallery = { maxSelection, target ->
                                    backStack.add(Destination.Gallery(maxSelection, target))
                                },
                                onOpenTemplates = { category -> backStack.add(Destination.Templates(category)) },
                                onOpenFrames = { category -> backStack.add(Destination.Frames(category)) },
                                onOpenTemplateEditor = { frame -> backStack.add(Destination.TemplatesEditor(frame)) },
                                onOpenFrameEditor = { frame -> backStack.add(Destination.FramesEditor(frame)) },
                                onOpenPip = { backStack.add(Destination.Pip) },
                                onOpenLayouts = { backStack.add(Destination.Layouts) },
                                onOpenLayout = { layout -> backStack.add(Destination.LayoutEditor(layout.name)) },
                                onOpenSettings = { backStack.add(Destination.Settings) },
                                onOpenPremium = { backStack.add(Destination.Premium()) },
                                onOpenProject = { imagePath -> backStack.add(Destination.Preview(imagePath)) },
                                onOpenPhotoTools = { backStack.add(Destination.PhotoTools) },
                                onOpenPhotoTool = { tool -> backStack.add(photoToolGallery(tool, settings.isPremium.value)) },
                            )
                        }
                    }

                    entry<Destination.Preview> { key ->
                        WithNavAnimatedScope {
                            PreviewScreen(
                                imagePath = key.imagePath,
                                onBack = goBack,
                                // The project's file is the editor's starting photo; the preview stays
                                // underneath, so Back from the editor returns to it. Saving the edit
                                // makes a new project and leaves this one as it was.
                                onEdit = { backStack.add(Destination.Editor(key.imagePath)) },
                            )
                        }
                    }

                    entry<Destination.Settings> {
                        SettingsScreen(
                            onBack = goBack,
                            onOpenLanguage = { backStack.add(Destination.Language(fromSettings = true)) },
                            onOpenPremium = { backStack.add(Destination.Premium()) },
                        )
                    }

                    entry<Destination.Premium>(metadata = slideUpMetadata()) { key ->
                        // Scoped to this entry: popping it without subscribing offers the pack.
                        key.pack?.let { pack -> koinViewModel<PremiumPackOfferOnLeave>(key = pack.name) { parametersOf(pack) } }
                        if (!key.fromSplash) {
                            LaunchedEffect(Unit) { OziAds.navigation.preloadClose(NavScreen.PREMIUM, settings.startupState()) }
                        }
                        PremiumScreen(
                            fromSplash = key.fromSplash,
                            onClose = {
                                if (key.fromSplash) nextStartupStep(key, NavScreen.PREMIUM)
                                else closeStartupScreen(key, NavScreen.PREMIUM)
                            },
                        )
                    }

                    entry<Destination.ProOffer>(metadata = slideUpMetadata()) { key ->
                        key.pack?.let { pack -> koinViewModel<PremiumPackOfferOnLeave>(key = pack.name) { parametersOf(pack) } }
                        ProOfferScreen(onClose = goBack, feature = key.feature)
                    }

                    entry<Destination.LaunchOffer>(metadata = slideUpMetadata()) { key ->
                        LaunchOfferScreen(onClose = { nextStartupStep(key, NavScreen.OFFER) })
                    }

                    entry<Destination.ProEditor>(metadata = slideUpMetadata()) {
                        ProEditorScreen(onBack = goBack)
                    }

                    entry<Destination.Templates>(metadata = slideUpMetadata()) { key ->
                        WithNavAnimatedScope {
                            TemplatesScreen(
                                initialCategory = key.category,
                                onBack = goBack,
                                onOpenEditor = { frame -> backStack.add(Destination.TemplatesEditor(frame)) },
                                onOpenPremium = { backStack.add(Destination.Premium()) },
                            )
                        }
                    }

                    entry<Destination.TemplatesEditor> { key ->
                        WithNavAnimatedScope {
                            TemplatesEditorScreen(
                                frame = key.frame,
                                onBack = goBack,
                                // The baked template is already in the session; the template editor stays
                                // underneath so Back from the editor returns to it for further tweaks.
                                onDone = { backStack.add(Destination.Editor()) },
                                onPremium = { backStack.add(Destination.Premium(pack = PremiumPack.Templates)) },
                            )
                        }
                    }

                    entry<Destination.Pip>(metadata = slideUpMetadata()) {
                        PipScreen(
                            onBack = goBack,
                            onTemplateSelected = { template ->
                                backStack.add(Destination.Gallery(template.slots.size, GalleryTarget.Pip, template.name))
                            },
                        )
                    }

                    entry<Destination.PipEditor> { key ->
                        PipEditorScreen(
                            templateName = key.templateName,
                            imagePaths = key.imagePaths,
                            onBack = goBack,
                            // Like Collage: the baked picture is in the session and the Pip editor stays
                            // underneath, so Back from the photo editor returns to it for further tweaks.
                            onApplied = { backStack.add(Destination.Editor()) },
                            onPremium = { backStack.add(Destination.Premium()) },
                        )
                    }

                    entry<Destination.Frames>(metadata = slideUpMetadata()) { key ->
                        WithNavAnimatedScope {
                            FramesScreen(
                                initialCategory = key.category,
                                onBack = goBack,
                                onOpenEditor = { frame -> backStack.add(Destination.FramesEditor(frame)) },
                                onOpenPremium = { backStack.add(Destination.Premium()) },
                            )
                        }
                    }

                    entry<Destination.FramesEditor> { key ->
                        WithNavAnimatedScope {
                            TemplatesEditorScreen(
                                frame = key.frame,
                                title = tr("Frames"),
                                // Home's frames are photo templates too: the Templates pack (and its sheet) covers
                                // them. PremiumPack.Frames is the decorative borders (the Shop's Border tab, Frame tool).
                                premiumPack = PremiumPack.Templates,
                                proOfferFeature = ProOfferFeature.PhotoFrames,
                                onBack = goBack,
                                // Same as Templates: the baked frame is in the session and the frame editor
                                // stays underneath, so Back from the editor returns to it.
                                onDone = { backStack.add(Destination.Editor()) },
                                onPremium = { backStack.add(Destination.Premium(pack = PremiumPack.Templates)) },
                            )
                        }
                    }

                    entry<Destination.Gallery>(metadata = slideUpMetadata()) { key ->
                        GalleryScreen(
                            maxSelection = key.maxSelection,
                            keepOriginals = key.target == GalleryTarget.PhotoTool,
                            onBack = goBack,
                            onImagesSelected = { imagePaths ->
                                when (key.target) {
                                    GalleryTarget.Editor -> backStack.add(Destination.Editor(imagePaths.first()))
                                    GalleryTarget.EditorFilter ->
                                        backStack.add(Destination.Editor(imagePaths.first(), openFilter = true))
                                    GalleryTarget.Collage ->
                                        backStack.add(Destination.CollageEditor(imagePaths, key.collageLayout))
                                    GalleryTarget.Freestyle -> backStack.add(Destination.FreestyleEditor(imagePaths))
                                    GalleryTarget.BackgroundRemover ->
                                        backStack.add(Destination.BackgroundRemoverCrop(imagePaths.first()))
                                    GalleryTarget.Pip ->
                                        backStack.add(Destination.PipEditor(key.pipTemplate.orEmpty(), imagePaths))
                                    GalleryTarget.PhotoTool ->
                                        backStack.add(Destination.PhotoTool(key.photoTool ?: PhotoTool.Resize, imagePaths))
                                }
                                backStack.remove(key)
                            },
                        )
                    }

                    entry<Destination.Layouts>(metadata = slideUpMetadata()) {
                        LayoutsScreen(
                            onBack = goBack,
                            onOpenLayout = { layout -> backStack.add(Destination.LayoutEditor(layout.name)) },
                            onOpenPremium = { backStack.add(Destination.Premium()) },
                        )
                    }

                    entry<Destination.LayoutEditor> { key ->
                        LayoutEditorScreen(
                            layoutName = key.layoutName,
                            onBack = goBack,
                            // Like Collage: the baked layout is in the session and this screen stays
                            // underneath, so Back from the photo editor returns to it for further tweaks.
                            onDone = { backStack.add(Destination.Editor()) },
                            onPremium = { backStack.add(Destination.Premium()) },
                        )
                    }

                    entry<Destination.CollageEditor> { key ->
                        CollageEditorScreen(
                            imagePaths = key.imagePaths,
                            layoutName = key.layoutName,
                            onBack = goBack,
                            // The baked collage is already in the session; the collage stays underneath so
                            // Back from the editor returns to it for further layout tweaks.
                            onOpenEditor = { backStack.add(Destination.Editor()) },
                            onPremium = { backStack.add(Destination.Premium()) },
                        )
                    }

                    entry<Destination.FreestyleEditor> { key ->
                        FreestyleEditorScreen(
                            imagePaths = key.imagePaths,
                            onBack = goBack,
                            // Same as Collage: the baked canvas is in the session, and the freestyle stays
                            // underneath so Back from the editor returns to it for further tweaks.
                            onOpenEditor = { backStack.add(Destination.Editor()) },
                            onPremium = { backStack.add(Destination.Premium()) },
                        )
                    }

                    entry<Destination.Editor> { key ->
                        EditorScreen(
                            imagePath = key.imagePath,
                            openFilterOnLoad = key.openFilter,
                            onBack = goBack,
                            onDone = { backStack.add(Destination.SaveImage) },
                            onOpenPremium = { backStack.add(Destination.Premium()) },
                        )
                    }

                    entry<Destination.SaveImage>(metadata = slideUpMetadata()) {
                        WithNavAnimatedScope {
                            SaveImageScreen(
                                onBack = goBack,
                                onSaved = { imagePath ->
                                    usage.onImageSaved()
                                    backStack.add(Destination.ShareImage(imagePath))
                                },
                                onOpenPremium = { backStack.add(Destination.Premium()) },
                            )
                        }
                    }

                    entry<Destination.ShareImage> { key ->
                        // The collage (or layout) editor stays underneath Editor → Save → Share, so its
                        // presence in the back stack says this image came from a collage flow. Someone who
                        // just made a collage is offered Freestyle instead; every other flow offers a collage.
                        val suggestion = if (backStack.any { it is Destination.CollageEditor || it is Destination.LayoutEditor }) {
                            ShareSuggestion.Freestyle
                        } else {
                            ShareSuggestion.NewCollage
                        }
                        WithNavAnimatedScope {
                            ShareImageScreen(
                                imagePath = key.imagePath,
                                onBack = goBack,
                                onHome = { backStack.popToHome() },
                                suggestion = suggestion,
                                onSuggestion = {
                                    backStack.popToHome()
                                    when (suggestion) {
                                        ShareSuggestion.Freestyle ->
                                            backStack.add(Destination.Gallery(FreestyleMaxSelection, GalleryTarget.Freestyle))
                                        ShareSuggestion.NewCollage ->
                                            backStack.add(Destination.Gallery(CollageMaxSelection, GalleryTarget.Collage))
                                    }
                                },
                            )
                        }
                    }

                    entry<Destination.BackgroundRemoverCrop> { key ->
                        WithNavAnimatedScope {
                            BackgroundRemoverCropScreen(
                                imagePath = key.imagePath,
                                onBack = goBack,
                                // The crop stays underneath, so Back from the eraser returns to re-crop.
                                onCropped = { backStack.add(Destination.BackgroundRemoverEditor) },
                            )
                        }
                    }

                    entry<Destination.BackgroundRemoverEditor> {
                        WithNavAnimatedScope {
                            BackgroundRemoverEditorScreen(
                                onBack = goBack,
                                // The cut-out is in the session and the eraser stays underneath, so Back from
                                // the background picker returns to it for further touch-ups.
                                onApplied = { backStack.add(Destination.SetBackground) },
                                onOpenPremium = { backStack.add(Destination.Premium()) },
                            )
                        }
                    }

                    entry<Destination.Shop>(metadata = slideUpMetadata()) { key ->
                        ShopScreen(initialTab = key.tab, onBack = goBack)
                    }

                    entry<Destination.PhotoTools>(metadata = slideUpMetadata()) {
                        PhotoToolsScreen(
                            onBack = goBack,
                            onOpenTool = { tool -> backStack.add(photoToolGallery(tool, settings.isPremium.value)) },
                            onOpenPremium = { backStack.add(Destination.Premium()) },
                        )
                    }

                    entry<Destination.PhotoTool> { key ->
                        PhotoToolScreen(
                            tool = key.tool,
                            imagePaths = key.imagePaths,
                            onBack = goBack,
                            // The tool stays underneath, so Back from the share screen returns to it.
                            onSaved = { sharePath ->
                                usage.onImageSaved()
                                backStack.add(Destination.ShareImage(sharePath))
                            },
                            onOpenPremium = { backStack.add(Destination.Premium()) },
                        )
                    }

                    entry<Destination.SetBackground> {
                        // Like Collage: the flattened photo is in the session and this screen stays
                        // underneath, so Back from the photo editor returns here to try another backdrop.
                        SetBackgroundScreen(
                            onBack = goBack,
                            onApplied = { backStack.add(Destination.Editor()) },
                            onPremium = { backStack.add(Destination.Premium()) },
                        )
                    }

                },
            )
            // Over every entry: the pack offer is made as a paywall is left, on what is under it.
            PremiumPackSheetHost()
        }
    }
}

/** Exposes this entry's animated scope to [org.example.project.ui.common.navSharedElement]. */
@Composable
private fun WithNavAnimatedScope(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalNavAnimatedScope provides LocalNavAnimatedContentScope.current, content = content)
}

/** The photo picker for [tool]: one photo for a free user, a batch for a subscriber. */
private fun photoToolGallery(tool: PhotoTool, isPremium: Boolean): Destination.Gallery =
    Destination.Gallery(if (isPremium) PhotoToolBatchMax else 1, GalleryTarget.PhotoTool, photoTool = tool)

/** Drops every entry above [Destination.Home], so finishing a flow lands back on the home screen. */
private fun MutableList<NavKey>.popToHome() {
    val home = indexOf(Destination.Home)
    if (home == -1) {
        clear()
        add(Destination.Home)
    } else {
        while (size > home + 1) removeLastOrNull()
    }
}

