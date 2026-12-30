package id.esseckers.pursuitofwind.feature.spots.presentation.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import id.esseckers.pursuitofwind.core.designsystem.component.ActionButton
import id.esseckers.pursuitofwind.core.designsystem.component.AppSnackbarHost
import id.esseckers.pursuitofwind.core.designsystem.component.MessageState
import id.esseckers.pursuitofwind.core.designsystem.component.RefreshNoticeBanner
import id.esseckers.pursuitofwind.core.designsystem.component.Skeleton
import id.esseckers.pursuitofwind.core.designsystem.component.SourceCredit
import id.esseckers.pursuitofwind.core.designsystem.component.TabTitle
import id.esseckers.pursuitofwind.core.designsystem.component.screenInsets
import id.esseckers.pursuitofwind.core.designsystem.icon.AppIcons
import id.esseckers.pursuitofwind.core.designsystem.theme.Sizes
import id.esseckers.pursuitofwind.core.designsystem.theme.Spacing
import id.esseckers.pursuitofwind.core.map.SpotMap
import id.esseckers.pursuitofwind.core.refresh.RefreshNotice
import id.esseckers.pursuitofwind.core.resources.Res
import id.esseckers.pursuitofwind.core.resources.action_add_spot
import id.esseckers.pursuitofwind.core.resources.action_refresh
import id.esseckers.pursuitofwind.core.resources.action_retry
import id.esseckers.pursuitofwind.core.resources.banner_spots_failed
import id.esseckers.pursuitofwind.core.resources.banner_spots_offline
import id.esseckers.pursuitofwind.core.resources.map_source
import id.esseckers.pursuitofwind.core.resources.map_source_open
import id.esseckers.pursuitofwind.core.resources.my_spots_about_all
import id.esseckers.pursuitofwind.core.resources.my_spots_about_forecast
import id.esseckers.pursuitofwind.core.resources.my_spots_empty_body
import id.esseckers.pursuitofwind.core.resources.my_spots_empty_title
import id.esseckers.pursuitofwind.core.resources.my_spots_error_title
import id.esseckers.pursuitofwind.core.resources.my_spots_in_forecast
import id.esseckers.pursuitofwind.core.resources.my_spots_loading
import id.esseckers.pursuitofwind.core.resources.my_spots_tab_all
import id.esseckers.pursuitofwind.core.resources.my_spots_title
import id.esseckers.pursuitofwind.core.resources.spots_none_in_forecast_body
import id.esseckers.pursuitofwind.core.resources.spots_none_in_forecast_title
import id.esseckers.pursuitofwind.feature.spots.presentation.model.MySpotUi
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsIntent
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState.Content
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsTab
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The Spots tab: the spots Today gives an answer for, all of the rider's spots beside them, and "Add a spot". Stateless;
 * `SpotsRoute` connects it to its ViewModel and shows [snackbarHostState]'s messages (removed, with undo; a change that
 * could not be saved). [map] draws the small map of each card. The list is fetched as the tab opens and on a pull;
 * screen readers get a "Refresh" action on the title for the pull.
 */
@Composable
internal fun SpotsScreen(
    state: SpotsState,
    map: SpotMap,
    onIntent: (SpotsIntent) -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val refresh = { onIntent(SpotsIntent.Refresh) }
    val refreshLabel = stringResource(Res.string.action_refresh)
    val refreshAction =
        remember(refreshLabel, refresh) {
            listOf(
                CustomAccessibilityAction(refreshLabel) {
                    refresh()
                    true
                },
            )
        }
    Scaffold(
        modifier = modifier,
        topBar = {
            Column {
                TabTitle(title = stringResource(Res.string.my_spots_title), modifier = Modifier.semantics { customActions = refreshAction })
                if (state.showsTabs) SpotsTabs(state.tab, onShow = { onIntent(SpotsIntent.ShowTab(it)) })
            }
        },
        snackbarHost = { AppSnackbarHost(snackbarHostState) },
        contentWindowInsets = screenInsets(),
        floatingActionButton = {
            if (state.showsAddSpot) {
                AddSpotButton(onClick = { onIntent(SpotsIntent.AddSpot) })
            }
        },
    ) { padding ->
        // Each list keeps its own place while the rider turns between the two, and past an empty one.
        val scrolls = SpotsTab.entries.associateWith { key(it) { rememberLazyListState() } }
        Refreshable(state, refresh, modifier = Modifier.padding(padding)) {
            when (val content = state.content) {
                Content.Loading -> LoadingSpots()
                Content.Empty -> NoSpots(onAdd = { onIntent(SpotsIntent.AddSpot) })
                is Content.Error -> SpotsError(content.message, refresh)
                Content.NoneInForecast -> NoneInForecast(state, onIntent)
                is Content.Ready -> SpotList(content.spots, state, map, onIntent, scroll = scrolls.getValue(state.tab))
            }
        }
        state.removal?.let { removal ->
            RemoveSpotDialog(
                name = removal.name,
                onConfirm = { onIntent(SpotsIntent.Remove(removal.id)) },
                onDismiss = { onIntent(SpotsIntent.KeepSpot) },
            )
        }
    }
}

/** Pull to refresh around [content]. */
@Composable
private fun Refreshable(
    state: SpotsState,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    PullToRefreshBox(
        isRefreshing = state.isRefreshing && state.content != Content.Loading,
        onRefresh = onRefresh,
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        content()
    }
}

/** The spots in the forecast, and all of them. */
@Composable
private fun SpotsTabs(
    selected: SpotsTab,
    onShow: (SpotsTab) -> Unit,
) {
    PrimaryTabRow(selectedTabIndex = selected.ordinal, containerColor = Color.Transparent) {
        SpotsTab.entries.forEach { tab ->
            Tab(
                selected = tab == selected,
                onClick = { onShow(tab) },
                unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                text = { Text(stringResource(if (tab == SpotsTab.ALL) Res.string.my_spots_tab_all else Res.string.my_spots_in_forecast)) },
                modifier = Modifier.testTag("myspots.tab.${tab.name}"),
            )
        }
    }
}

@Composable
private fun AddSpotButton(onClick: () -> Unit) {
    // The overload with a content slot: its text is always shown and read, unlike the one that can fold it away.
    ExtendedFloatingActionButton(onClick = onClick, modifier = Modifier.testTag("myspots.add")) {
        Icon(imageVector = AppIcons.Plus, contentDescription = null, modifier = Modifier.size(Sizes.icon))
        Spacer(modifier = Modifier.width(Spacing.s))
        Text(text = stringResource(Res.string.action_add_spot))
    }
}

@Composable
private fun SpotList(
    spots: List<MySpotUi>,
    state: SpotsState,
    map: SpotMap,
    onIntent: (SpotsIntent) -> Unit,
    scroll: LazyListState,
) {
    LazyColumn(
        state = scroll,
        modifier = Modifier.widthIn(max = Sizes.contentMaxWidth).fillMaxSize().testTag("myspots.list"),
        contentPadding = PaddingValues(start = Spacing.m, end = Spacing.m, top = Spacing.s, bottom = Sizes.fabClearance),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        state.notice?.let {
            item(key = "notice") { SpotsNotice(it, onIntent) }
        }
        item(key = "about") {
            Text(
                text = stringResource(if (state.tab == SpotsTab.ALL) Res.string.my_spots_about_all else Res.string.my_spots_about_forecast),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        items(spots, key = { it.id.value }, contentType = { "spot" }) { spot ->
            SpotCard(spot = spot, map = map, onIntent = onIntent)
        }
        // Once for all the small maps, which show no credits of their own.
        item(key = "mapSource") {
            SourceCredit(
                text = stringResource(Res.string.map_source),
                openLabel = stringResource(Res.string.map_source_open),
                onOpen = { onIntent(SpotsIntent.OpenMapSource) },
                modifier = Modifier.testTag("myspots.mapSource"),
            )
        }
    }
}

@Composable
private fun LoadingSpots() {
    val description = stringResource(Res.string.my_spots_loading)
    Column(
        modifier =
            Modifier
                .widthIn(max = Sizes.contentMaxWidth)
                .fillMaxWidth()
                .padding(Spacing.m)
                .semantics { contentDescription = description }
                .testTag("myspots.loading"),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        repeat(PLACEHOLDER_CARDS) { Skeleton(modifier = Modifier.fillMaxWidth().height(Sizes.cardPlaceholder)) }
    }
}

@Composable
private fun NoSpots(onAdd: () -> Unit) {
    // Scrollable, so the pull-to-refresh gesture works on this state too.
    Box(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("myspots.empty")) {
        MessageState(
            icon = AppIcons.Pin,
            title = stringResource(Res.string.my_spots_empty_title),
            body = stringResource(Res.string.my_spots_empty_body),
            action = {
                ActionButton(
                    text = stringResource(Res.string.action_add_spot),
                    onClick = onAdd,
                    modifier = Modifier.testTag("myspots.addFirst"),
                )
            },
        )
    }
}

/** The last refresh failed: what is shown is the saved list. */
@Composable
private fun SpotsNotice(
    notice: RefreshNotice,
    onIntent: (SpotsIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    RefreshNoticeBanner(
        notice = notice,
        offline = Res.string.banner_spots_offline,
        failed = Res.string.banner_spots_failed,
        tagPrefix = "myspots",
        onRetry = { onIntent(SpotsIntent.Refresh) },
        modifier = modifier,
    )
}

/** There are spots, but Today counts none of them. */
@Composable
private fun NoneInForecast(
    state: SpotsState,
    onIntent: (SpotsIntent) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("myspots.noneInForecast")) {
        state.notice?.let { SpotsNotice(it, onIntent, modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s)) }
        MessageState(
            icon = AppIcons.Pin,
            title = stringResource(Res.string.spots_none_in_forecast_title),
            body = stringResource(Res.string.spots_none_in_forecast_body),
            action = {
                ActionButton(
                    text = stringResource(Res.string.my_spots_tab_all),
                    onClick = { onIntent(SpotsIntent.ShowTab(SpotsTab.ALL)) },
                    modifier = Modifier.testTag("myspots.showAll"),
                )
            },
        )
    }
}

@Composable
private fun SpotsError(
    message: StringResource,
    onRetry: () -> Unit,
) {
    Box(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("myspots.error")) {
        MessageState(
            icon = AppIcons.CloudOff,
            title = stringResource(Res.string.my_spots_error_title),
            body = stringResource(message),
            action = {
                ActionButton(
                    text = stringResource(Res.string.action_retry),
                    onClick = onRetry,
                    modifier = Modifier.testTag("myspots.retry"),
                )
            },
        )
    }
}

private const val PLACEHOLDER_CARDS = 2
