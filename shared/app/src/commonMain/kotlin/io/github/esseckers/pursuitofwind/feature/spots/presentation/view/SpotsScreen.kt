package io.github.esseckers.pursuitofwind.feature.spots.presentation.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.esseckers.pursuitofwind.core.designsystem.component.ActionButton
import io.github.esseckers.pursuitofwind.core.designsystem.component.AppSnackbarHost
import io.github.esseckers.pursuitofwind.core.designsystem.component.BarIconButton
import io.github.esseckers.pursuitofwind.core.designsystem.component.MessageState
import io.github.esseckers.pursuitofwind.core.designsystem.component.RefreshNoticeBanner
import io.github.esseckers.pursuitofwind.core.designsystem.component.Skeleton
import io.github.esseckers.pursuitofwind.core.designsystem.component.TabTitle
import io.github.esseckers.pursuitofwind.core.designsystem.component.screenInsets
import io.github.esseckers.pursuitofwind.core.designsystem.icon.AppIcons
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Sizes
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Spacing
import io.github.esseckers.pursuitofwind.core.map.CatalogView
import io.github.esseckers.pursuitofwind.core.map.CatalogViewSwitch
import io.github.esseckers.pursuitofwind.core.map.SpotMap
import io.github.esseckers.pursuitofwind.core.map.SpotMapUi
import io.github.esseckers.pursuitofwind.core.refresh.RefreshNotice
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.action_add_spots
import io.github.esseckers.pursuitofwind.core.resources.action_refresh
import io.github.esseckers.pursuitofwind.core.resources.action_retry
import io.github.esseckers.pursuitofwind.core.resources.banner_spots_failed
import io.github.esseckers.pursuitofwind.core.resources.banner_spots_offline
import io.github.esseckers.pursuitofwind.core.resources.my_spots_empty_body
import io.github.esseckers.pursuitofwind.core.resources.my_spots_empty_title
import io.github.esseckers.pursuitofwind.core.resources.my_spots_error_title
import io.github.esseckers.pursuitofwind.core.resources.my_spots_intro
import io.github.esseckers.pursuitofwind.core.resources.my_spots_loading
import io.github.esseckers.pursuitofwind.core.resources.spot_map_description
import io.github.esseckers.pursuitofwind.core.resources.spot_map_offline
import io.github.esseckers.pursuitofwind.core.resources.spot_map_open
import io.github.esseckers.pursuitofwind.core.resources.tab_spots
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.MySpotUi
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsIntent
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState.Content
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The Spots tab: the followed spots, each changed in place and saved at once, and "Add spots" to the catalog. They show
 * on [map] (first) with every spot of the catalog, the followed ones in another colour, or as a list; the list is what
 * shows when the base map cannot load. Stateless; `SpotsRoute` connects it to its ViewModel and shows
 * [snackbarHostState]'s messages (removed, with undo; a change that could not be saved). Pull to refresh; screen readers get a "Refresh"
 * action on the title instead.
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
            SpotsTopBar(refreshLabel, refreshAction, refresh)
        },
        snackbarHost = { AppSnackbarHost(snackbarHostState) },
        contentWindowInsets = screenInsets(),
        floatingActionButton = {
            if (state.showsAddSpots) {
                AddSpotsButton(onClick = { onIntent(SpotsIntent.AddSpots) })
            }
        },
    ) { padding ->
        val content = state.content
        if (state.showSwitch) {
            SwitchedSpots(state, map, onIntent, Modifier.padding(padding))
        } else {
            Refreshable(state, refresh, modifier = Modifier.padding(padding)) {
                when (content) {
                    Content.Loading -> LoadingSpots()
                    Content.Empty -> NoSpots(onAdd = { onIntent(SpotsIntent.AddSpots) })
                    is Content.Error -> SpotsError(content.message, refresh)
                    is Content.Ready -> Unit
                }
            }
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

/** The followed spots, or none: the switch, and the map or the list under it. */
@Composable
private fun SwitchedSpots(
    state: SpotsState,
    map: SpotMap,
    onIntent: (SpotsIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        CatalogViewSwitch(
            view = state.view,
            onChoose = { onIntent(SpotsIntent.Show(it)) },
            tagPrefix = "myspots",
            modifier = Modifier.padding(start = Spacing.m, end = Spacing.m, top = Spacing.s),
        )
        val shown = state.map
        when {
            state.view == CatalogView.MAP && shown != null -> {
                SpotsOnMap(
                    shown,
                    state.mapNotice,
                    state.baseMapFailed,
                    state.locationNotice,
                    map,
                    onIntent,
                )
            }

            state.mapPending -> {
                LoadingSpots()
            }

            else -> {
                Refreshable(state, { onIntent(SpotsIntent.Refresh) }) {
                    when (val content = state.content) {
                        is Content.Ready -> SpotList(content.spots, state.notice, onIntent)
                        else -> NoSpots(onAdd = { onIntent(SpotsIntent.AddSpots) })
                    }
                }
            }
        }
    }
}

/** The title with a refresh button, which works in both views; the list also pulls to refresh. */
@Composable
private fun SpotsTopBar(
    refreshLabel: String,
    refreshAction: List<CustomAccessibilityAction>,
    onRefresh: () -> Unit,
) {
    Row(verticalAlignment = Alignment.Bottom) {
        TabTitle(
            title = stringResource(Res.string.tab_spots),
            modifier = Modifier.weight(1f).semantics { customActions = refreshAction },
        )
        BarIconButton(
            icon = AppIcons.Refresh,
            label = refreshLabel,
            onClick = onRefresh,
            modifier =
                Modifier
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End))
                    .testTag("myspots.refresh"),
        )
    }
}

@Composable
private fun AddSpotsButton(onClick: () -> Unit) {
    // The overload with a content slot: its text is always shown and read, unlike the one that can fold it away.
    ExtendedFloatingActionButton(onClick = onClick, modifier = Modifier.testTag("myspots.add")) {
        Icon(imageVector = AppIcons.Plus, contentDescription = null, modifier = Modifier.size(Sizes.icon))
        Spacer(modifier = Modifier.width(Spacing.s))
        Text(text = stringResource(Res.string.action_add_spots))
    }
}

@Composable
private fun SpotList(
    spots: List<MySpotUi>,
    notice: RefreshNotice?,
    onIntent: (SpotsIntent) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.widthIn(max = Sizes.contentMaxWidth).fillMaxSize().testTag("myspots.list"),
        contentPadding = PaddingValues(start = Spacing.m, end = Spacing.m, top = Spacing.s, bottom = Sizes.fabClearance),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        item(key = "intro") {
            Text(
                text = stringResource(Res.string.my_spots_intro),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        notice?.let {
            item(key = "notice") {
                RefreshNoticeBanner(
                    notice = it,
                    offline = Res.string.banner_spots_offline,
                    failed = Res.string.banner_spots_failed,
                    tagPrefix = "myspots",
                    onRetry = { onIntent(SpotsIntent.Refresh) },
                )
            }
        }
        items(spots, key = { it.id.value }) { spot ->
            SpotCard(
                spot = spot,
                onToggleFavorite = { onIntent(SpotsIntent.ToggleFavorite(spot.id)) },
                onDrive = { step -> onIntent(SpotsIntent.ChangeDrive(spot.id, step)) },
                onOpen = { onIntent(SpotsIntent.OpenSpot(spot.id)) },
                onRemove = { onIntent(SpotsIntent.Remove(spot.id)) },
                onChangeOnMap = { onIntent(SpotsIntent.ChangeOnMap(spot.id)) },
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
                    text = stringResource(Res.string.action_add_spots),
                    onClick = onAdd,
                    modifier = Modifier.testTag("myspots.addFirst"),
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
