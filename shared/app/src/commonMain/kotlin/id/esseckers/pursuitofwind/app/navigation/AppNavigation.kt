package id.esseckers.pursuitofwind.app.navigation

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.material3.adaptive.navigation.BackNavigationBehavior
import androidx.compose.material3.adaptive.navigation3.rememberListDetailSceneStrategy
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItem
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.EntryProviderScope
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import id.esseckers.pursuitofwind.app.language.AppLanguageScope
import id.esseckers.pursuitofwind.core.designsystem.icon.AppIcons
import id.esseckers.pursuitofwind.core.designsystem.theme.Sizes
import id.esseckers.pursuitofwind.core.resources.Res
import id.esseckers.pursuitofwind.core.resources.tab_profile
import id.esseckers.pursuitofwind.core.resources.tab_spots
import id.esseckers.pursuitofwind.core.resources.tab_today
import id.esseckers.pursuitofwind.data.model.AppLanguage
import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileMode
import id.esseckers.pursuitofwind.feature.profile.presentation.navigation.ProfileRoute
import id.esseckers.pursuitofwind.feature.spotdetail.presentation.navigation.SpotDetailRoute
import id.esseckers.pursuitofwind.feature.spotmap.presentation.navigation.SpotMapRoute
import id.esseckers.pursuitofwind.feature.spots.presentation.navigation.SpotsRoute
import id.esseckers.pursuitofwind.feature.today.presentation.navigation.TodayRoute
import id.esseckers.pursuitofwind.feature.welcome.presentation.navigation.WelcomeRoute
import id.esseckers.pursuitofwind.feature.windquestion.presentation.navigation.WindQuestionRoute
import id.esseckers.pursuitofwind.feature.windquestion.presentation.viewmodel.WindQuestionViewModel
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/**
 * The app's screens and how they connect (Navigation 3). A rider without a profile starts at Welcome and goes through
 * onboarding (profile, then the first spot) to Today; a rider with a profile but no spot starts at the map to add one;
 * everyone else starts at Today. Today, Spots and Profile are tabs ([AppTab]): each tab's screen carries the tabs (a
 * bar, or a rail on a wide window). A screen takes the place of another at once, tabs included: nothing slides or fades
 * ([noTransition]). Everything shows in the rider's language (`AppLanguage`).
 *
 * The back stack is a list of [Destination]s in saved state; every entry gets its own ViewModel store, so a screen's
 * ViewModel lives exactly as long as the screen is on the stack. Features do not know each other: this is the only
 * place where, say, Today's "open a spot" becomes the spot detail screen, and where "Route" or "Share" on any of them
 * becomes the question how the wind was, asked over Today the next time the app is opened after the session.
 */
@Composable
internal fun AppNavigation(modifier: Modifier = Modifier) {
    val start = rememberStartDestination()
    val language = rememberAppLanguage()
    // Reading the cached profile and language takes a moment; the theme's background shows meanwhile.
    if (start == null || language == null) {
        Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {}
    } else {
        AppNavigation(start = start, language = language, modifier = modifier)
    }
}

/**
 * The navigation from [start] on a fresh launch, in [language]; after process death, the saved back stack wins. With
 * room for two panes, a spot opened from the Spots list shows beside it (the list-detail scene); everything else shows
 * one screen at a time.
 */
@OptIn(ExperimentalMaterial3AdaptiveApi::class)
@Composable
internal fun AppNavigation(
    start: Destination,
    language: AppLanguage,
    modifier: Modifier = Modifier,
) {
    val backStack = rememberNavBackStack(navigationConfiguration, start)
    val navigator = remember(backStack) { Navigator(backStack) }
    val links: PendingLinks = koinInject()
    OpenLinks(links, navigator, riderIsSetUp = backStack.firstOrNull() == Destination.Today)
    StartOverWhenForgotten(navigator)
    // Outside the language scope, so a new language keeps the back stack and every screen's ViewModel. Saved state of
    // the screens (scroll positions) starts over with the language: its holder cannot be shared across the switch.
    val viewModels = rememberViewModelStoreNavEntryDecorator<NavKey>()
    // The app window's, not a screen's: it looks for a question when the app is opened, whatever screen that is on.
    val windQuestion: WindQuestionViewModel = koinViewModel()
    // Back pops one entry, as everywhere: from a forecast beside the list, back leaves the list with its placeholder.
    // The default pops until the panes change, and a placeholder in the detail pane counts as no change.
    val listDetail =
        rememberListDetailSceneStrategy<NavKey>(
            backNavigationBehavior = BackNavigationBehavior.PopLatest,
            directive = paneDirective(),
        )
    AppLanguageScope(language) {
        NavDisplay(
            backStack = backStack,
            // Behind the screens: the gap between two panes shows the theme's background, not the window's.
            modifier = modifier.background(MaterialTheme.colorScheme.background),
            // System back (gesture, button, iOS swipe) always means the screen on top.
            onBack = navigator::back,
            entryDecorators = listOf(rememberSaveableStateHolderNavEntryDecorator(), viewModels),
            sceneStrategies = listOf(listDetail),
            transitionSpec = { noTransition() },
            popTransitionSpec = { noTransition() },
            // Under the back gesture the screen on top stays until the gesture is through, then the one below is there.
            predictivePopTransitionSpec = { EnterTransition.None togetherWith ExitTransition.KeepUntilTransitionsFinished },
            entryProvider = entries(navigator, onPlanned = windQuestion::onPlanned),
        )
        WindQuestionRoute(windQuestion, visible = backStack.lastOrNull() == Destination.Today)
    }
}

/**
 * Each destination's screen, with its navigation lambdas. [onPlanned] hears of every spot the rider opens the way to or
 * shares, with the day they did it from, if any.
 */
private fun entries(
    navigator: Navigator,
    onPlanned: (SpotId, LocalDate?) -> Unit,
): (NavKey) -> NavEntry<NavKey> =
    entryProvider {
        onboarding(navigator)
        tabs(navigator, onPlanned)
        screensOnTop(navigator, onPlanned)
    }

/** Welcome, the rider's profile, and the map to add the first spot, which the screens that show spots open too. */
private fun EntryProviderScope<NavKey>.onboarding(navigator: Navigator) {
    entry<Destination.Welcome> {
        WelcomeRoute(onGetStarted = { navigator.open(Destination.SetUpProfile) })
    }
    entry<Destination.SetUpProfile> { key ->
        ProfileRoute(
            mode = ProfileMode.SET_UP,
            onContinue = { navigator.open(Destination.SpotMap()) },
            onBack = { navigator.back(from = key) },
        )
    }
    entry<Destination.SpotMap> { key ->
        SpotMapRoute(
            editing = key.editing?.let(::SpotId),
            showing = key.showing?.let(::SpotId),
            // Read once: leaving the map changes what is under it.
            settingUp = remember { navigator.mapEndsSetup },
            onAdded = { navigator.finishMap(key, added = true) },
            onFinished = { navigator.finishMap(key, added = false) },
            onBack = { navigator.back(from = key) },
        )
    }
}

/** The tabs, each with the tab bar or rail beside it. */
private fun EntryProviderScope<NavKey>.tabs(
    navigator: Navigator,
    onPlanned: (SpotId, LocalDate?) -> Unit,
) {
    entry<Destination.Today> {
        TabScreen(AppTab.TODAY, navigator) {
            TodayRoute(
                onOpenSpot = { spotId, date -> navigator.open(Destination.SpotDetail(spotId.value, date)) },
                onOpenProfile = { navigator.selectTab(AppTab.PROFILE) },
                onAddSpot = { navigator.open(Destination.SpotMap()) },
                onOpenSpots = { navigator.selectTab(AppTab.SPOTS) },
                onPlanned = onPlanned,
            )
        }
    }
    entry<Destination.Spots>(metadata = spotListPane) {
        PaneInsets(away = WindowInsetsSides.End) {
            TabScreen(AppTab.SPOTS, navigator) {
                SpotsRoute(
                    onOpenSpot = { spotId -> navigator.openBesideList(Destination.SpotDetail(spotId.value, besideList = true)) },
                    onAddSpot = { navigator.open(Destination.SpotMap()) },
                    onChange = { spotId -> navigator.open(Destination.SpotMap(editing = spotId.value)) },
                    onRemoved = { spotId -> navigator.back(from = Destination.SpotDetail(spotId.value, besideList = true)) },
                    onPlanned = { spotId -> onPlanned(spotId, null) },
                )
            }
        }
    }
    entry<Destination.Profile> {
        TabScreen(AppTab.PROFILE, navigator) {
            ProfileRoute(mode = ProfileMode.TAB, onAccountDeleted = navigator::startOver)
        }
    }
}

/** Screens opened on top of a tab. */
private fun EntryProviderScope<NavKey>.screensOnTop(
    navigator: Navigator,
    onPlanned: (SpotId, LocalDate?) -> Unit,
) {
    entry<Destination.SpotDetail>(metadata = { key -> if (key.besideList) spotDetailPane else emptyMap() }) { key ->
        PaneInsets(away = WindowInsetsSides.Start) {
            SpotDetailRoute(
                spotId = SpotId(key.spotId),
                date = key.date,
                onBack = { navigator.back(from = key) },
                onOpenMap = { navigator.open(Destination.SpotMap(showing = key.spotId)) },
                onPlanned = { day -> onPlanned(SpotId(key.spotId), day) },
            )
        }
    }
}

/**
 * No transition: the screen that opens is there at once and the one before is gone, forward and back, between tabs and
 * between screens. The interface stays still; what changes is what the rider asked for.
 */
private fun noTransition(): ContentTransform = EnterTransition.None togetherWith ExitTransition.None

/**
 * [tab]'s screen with the tabs: a bar under it on a phone, a rail at its start on a wider window (a tablet, a foldable
 * open, a desktop window), as [tabsLayout] picks for the window. The tabs are part of the tab's screen, so they come
 * and go with it: a screen opened from the tab covers them, and back (also a predictive back) shows them again with the
 * tab.
 *
 * Under the tab is the bar, or beside the rail the navigation bar. The tab consumes the bar's whole height: the
 * scaffold only consumes the navigation bar under it, and a form's keyboard padding would count the bar itself too.
 * Beside the rail nothing covers the navigation bar, so the tab ends above it, as it ends above the bar on a phone.
 * Both are measured sizes, not positions, so they hold while the tab slides in or out. Every other inset is the tab's
 * own.
 */
@Composable
private fun TabScreen(
    tab: AppTab,
    navigator: Navigator,
    content: @Composable () -> Unit,
) {
    val layout = tabsLayout()
    var scaffoldHeight by remember { mutableIntStateOf(0) }
    NavigationSuiteScaffold(
        navigationItems = {
            AppTab.entries.forEach { item ->
                val (icon, label) = tabLook(item)
                NavigationSuiteItem(
                    selected = item == tab,
                    onClick = { navigator.selectTab(item) },
                    icon = { Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(Sizes.icon)) },
                    label = { Text(text = stringResource(label)) },
                    navigationSuiteType = layout,
                    modifier = Modifier.testTag("tab.${item.name.lowercase()}"),
                )
            }
        },
        modifier = Modifier.onSizeChanged { scaffoldHeight = it.height },
        navigationSuiteType = layout,
    ) {
        var tabHeight by remember { mutableIntStateOf(0) }
        // The bar's height, from the navigation bar up: what lies under the tab. Zero beside the rail.
        val underTab = WindowInsets(bottom = (scaffoldHeight - tabHeight).coerceAtLeast(0))
        val aboveNavigationBar =
            if (layout.isRail) Modifier.windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)) else Modifier
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .onSizeChanged { tabHeight = it.height }
                    .consumeWindowInsets(underTab)
                    .then(aboveNavigationBar),
        ) { content() }
    }
}

/** The tabs for this window: Material's choice, a bar at a compact width or a short window, a rail otherwise. */
@Composable
internal fun tabsLayout(): NavigationSuiteType = NavigationSuiteScaffoldDefaults.navigationSuiteType(currentWindowAdaptiveInfoV2())

internal val NavigationSuiteType.isRail: Boolean
    get() =
        this == NavigationSuiteType.WideNavigationRailCollapsed ||
            this == NavigationSuiteType.WideNavigationRailExpanded ||
            this == NavigationSuiteType.NavigationRail

private fun tabLook(tab: AppTab): Pair<ImageVector, StringResource> =
    when (tab) {
        AppTab.TODAY -> AppIcons.Wind to Res.string.tab_today
        AppTab.SPOTS -> AppIcons.Pin to Res.string.tab_spots
        AppTab.PROFILE -> AppIcons.Person to Res.string.tab_profile
    }
