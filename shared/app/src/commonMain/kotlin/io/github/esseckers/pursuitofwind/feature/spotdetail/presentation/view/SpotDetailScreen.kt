package io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.esseckers.pursuitofwind.core.designsystem.component.ActionButton
import io.github.esseckers.pursuitofwind.core.designsystem.component.AppSnackbarHost
import io.github.esseckers.pursuitofwind.core.designsystem.component.Disclaimer
import io.github.esseckers.pursuitofwind.core.designsystem.component.MessageState
import io.github.esseckers.pursuitofwind.core.designsystem.component.NavigationBarScrim
import io.github.esseckers.pursuitofwind.core.designsystem.component.RefreshNoticeBanner
import io.github.esseckers.pursuitofwind.core.designsystem.component.ScreenTopBar
import io.github.esseckers.pursuitofwind.core.designsystem.component.Skeleton
import io.github.esseckers.pursuitofwind.core.designsystem.component.contentEndInsets
import io.github.esseckers.pursuitofwind.core.designsystem.component.screenInsets
import io.github.esseckers.pursuitofwind.core.designsystem.icon.AppIcons
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Sizes
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Spacing
import io.github.esseckers.pursuitofwind.core.map.MapPreview
import io.github.esseckers.pursuitofwind.core.map.SpotMap
import io.github.esseckers.pursuitofwind.core.refresh.RefreshNotice
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.action_back
import io.github.esseckers.pursuitofwind.core.resources.action_refresh
import io.github.esseckers.pursuitofwind.core.resources.action_retry
import io.github.esseckers.pursuitofwind.core.resources.banner_offline
import io.github.esseckers.pursuitofwind.core.resources.banner_refresh_failed
import io.github.esseckers.pursuitofwind.core.resources.chart_legend
import io.github.esseckers.pursuitofwind.core.resources.empty_profile_body
import io.github.esseckers.pursuitofwind.core.resources.empty_profile_title
import io.github.esseckers.pursuitofwind.core.resources.error_title
import io.github.esseckers.pursuitofwind.core.resources.spot_loading
import io.github.esseckers.pursuitofwind.core.resources.spot_missing_body
import io.github.esseckers.pursuitofwind.core.resources.spot_missing_title
import io.github.esseckers.pursuitofwind.core.resources.spot_preview_description
import io.github.esseckers.pursuitofwind.core.resources.spot_preview_open
import io.github.esseckers.pursuitofwind.core.ui.dayLabel
import io.github.esseckers.pursuitofwind.core.ui.driveText
import io.github.esseckers.pursuitofwind.core.ui.updatedText
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailIntent
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailState
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailState.Content
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailState.Missing
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotHeaderUi
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

/**
 * One spot on one day: its map, the wind chart and the chosen hour in a line under it. Stateless; `SpotDetailRoute`
 * connects it to its ViewModel; [map] draws the preview of the spot and [onOpenMap] opens the app's map on it. The top bar
 * has a back button, so the system's back gesture is not the only way. The forecast refreshes when the screen appears
 * with an old one and when the rider pulls down; screen readers get a "Refresh" action on the title instead. "Route"
 * and "Share" float at the bottom centre, over the content, which ends clear of them; [onRoute] opens the way to the
 * spot's place in a maps app, and [snackbarHostState] says when no app could; [onShare] sends the spot, by its name and
 * place, to a friend. [onOpenForecastSource] opens the site of the forecast's source,
 * from the credit under the disclaimer.
 */
@Composable
internal fun SpotDetailScreen(
    state: SpotDetailState,
    map: SpotMap,
    onIntent: (SpotDetailIntent) -> Unit,
    onBack: () -> Unit,
    onOpenMap: () -> Unit,
    onRoute: (GeoPoint) -> Unit,
    onShare: (String, GeoPoint) -> Unit,
    onOpenForecastSource: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val refresh = { onIntent(SpotDetailIntent.Refresh) }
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
    // What the floating button and the navigation bar cover at the bottom: the content and the snackbars end clear of it.
    val route = state.route
    var routeHeight by remember { mutableIntStateOf(0) }
    // The height last measured is not read while the button does not show, so nothing has to reset it.
    val routeClear = if (route != null) with(LocalDensity.current) { routeHeight.toDp() } else 0.dp
    Scaffold(
        modifier = modifier,
        topBar = { SpotTopBar(state.header, state.updatedAgo, onBack, refreshAction) },
        snackbarHost = { AppSnackbarHost(snackbarHostState, modifier = Modifier.padding(bottom = routeClear)) },
        contentWindowInsets = screenInsets(),
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            val navigationBar = contentEndInsets().asPaddingValues().calculateBottomPadding()
            val bottomClear = if (route != null) maxOf(routeClear, navigationBar + Sizes.fabClearance) else Spacing.xs
            PullToRefreshBox(
                // While nothing is shown yet, the placeholders are the progress indicator.
                isRefreshing = state.isRefreshing && state.content != Content.Loading,
                onRefresh = refresh,
                modifier = Modifier.fillMaxSize(),
            ) {
                when (val content = state.content) {
                    Content.Loading -> LoadingChart()
                    is Content.Missing -> MissingContent(content.missing)
                    is Content.Error -> ErrorContent(content.message, bottomClear, refresh)
                    is Content.Ready -> ReadyContent(content, state, map, bottomClear, onIntent, onOpenMap, onOpenForecastSource)
                }
            }
            NavigationBarScrim(modifier = Modifier.align(Alignment.BottomCenter))
            route?.let {
                SpotActions(
                    spotName = state.header?.name.orEmpty(),
                    location = it,
                    onRoute = onRoute,
                    onShare = onShare,
                    modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { size -> routeHeight = size.height },
                )
            }
        }
    }
}

@Composable
private fun SpotTopBar(
    header: SpotHeaderUi?,
    updatedAgo: Duration?,
    onBack: () -> Unit,
    refreshAction: List<CustomAccessibilityAction>,
) {
    val facts = listOfNotNull(header?.drive?.let { driveText(it) }, updatedAgo?.let { updatedText(it) })
    ScreenTopBar(
        title = header?.name.orEmpty(),
        subtitle = facts.joinToString(" · ").ifEmpty { null },
        backLabel = stringResource(Res.string.action_back),
        onBack = onBack,
        modifier = Modifier.testTag("spot.header"),
        titleActions = refreshAction,
    )
}

@Composable
private fun ReadyContent(
    content: Content.Ready,
    state: SpotDetailState,
    map: SpotMap,
    bottomClear: Dp,
    onIntent: (SpotDetailIntent) -> Unit,
    onOpenMap: () -> Unit,
    onOpenForecastSource: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                // Scrolls behind the navigation bar and ends clear of it, and of the floating button.
                .windowInsetsPadding(contentEndInsets())
                .padding(top = Spacing.m, bottom = Spacing.m + bottomClear)
                .testTag("spot.ready"),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        val inset = Modifier.padding(horizontal = Spacing.m)
        val chart = content.chart
        Banner(state.notice, state.isRefreshing, onRetry = { onIntent(SpotDetailIntent.Refresh) }, modifier = inset)
        MapPreview(
            preview = content.map,
            map = map,
            baseMapFailed = state.baseMapFailed,
            height = rememberChartLayout(MaterialTheme.typography.labelSmall).total,
            description = stringResource(Res.string.spot_preview_description, state.header?.name.orEmpty()),
            openLabel = stringResource(Res.string.spot_preview_open),
            tag = "spot.map",
            onBaseMap = { onIntent(SpotDetailIntent.BaseMap(loaded = it)) },
            onOpen = onOpenMap,
            modifier = inset,
        )
        Text(
            text = dayLabel(content.day),
            style = MaterialTheme.typography.titleMedium,
            modifier = inset.semantics { heading() }.testTag("spot.day"),
        )
        WindChart(
            chart = chart,
            selected = content.selected.index,
            nowOffset = content.nowOffset,
            onSelectHour = { onIntent(SpotDetailIntent.SelectHour(chart.hours[it].start)) },
            modifier = Modifier.padding(end = Spacing.m),
        )
        Text(
            text = stringResource(Res.string.chart_legend),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = inset,
        )
        HourDetailsLine(details = content.selected, modifier = inset)
        Disclaimer(modifier = inset.padding(top = Spacing.s), onOpenSource = onOpenForecastSource)
    }
}

/** Why the chart may not be current. */
@Composable
private fun Banner(
    notice: RefreshNotice?,
    refreshing: Boolean,
    onRetry: () -> Unit,
    modifier: Modifier,
) {
    notice?.let {
        RefreshNoticeBanner(
            notice = it,
            offline = Res.string.banner_offline,
            failed = Res.string.banner_refresh_failed,
            tagPrefix = "spot",
            onRetry = onRetry,
            modifier = modifier,
            refreshing = refreshing,
        )
    }
}

@Composable
private fun LoadingChart() {
    val description = stringResource(Res.string.spot_loading)
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(Spacing.m)
                .testTag("spot.loading")
                .semantics { contentDescription = description },
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        Skeleton(modifier = Modifier.fillMaxWidth().height(Sizes.chartPlaceholder))
        Skeleton(modifier = Modifier.fillMaxWidth().height(Sizes.cardPlaceholder))
    }
}

@Composable
private fun MissingContent(missing: Missing) {
    // Scrollable, so the pull-to-refresh gesture works on this state too.
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(
                    rememberScrollState(),
                ).windowInsetsPadding(contentEndInsets())
                .testTag("spot.missing"),
    ) {
        when (missing) {
            Missing.PROFILE -> {
                MessageState(
                    icon = AppIcons.Person,
                    title = stringResource(Res.string.empty_profile_title),
                    body = stringResource(Res.string.empty_profile_body),
                )
            }

            Missing.SPOT -> {
                MessageState(
                    icon = AppIcons.Pin,
                    title = stringResource(Res.string.spot_missing_title),
                    body = stringResource(Res.string.spot_missing_body),
                )
            }
        }
    }
}

@Composable
private fun ErrorContent(
    message: StringResource,
    bottomClear: Dp,
    onRetry: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(contentEndInsets())
                .padding(bottom = bottomClear)
                .testTag("spot.error"),
    ) {
        MessageState(
            icon = AppIcons.CloudOff,
            title = stringResource(Res.string.error_title),
            body = stringResource(message),
            action = {
                ActionButton(text = stringResource(Res.string.action_retry), onClick = onRetry, modifier = Modifier.testTag("spot.retry"))
            },
        )
    }
}
