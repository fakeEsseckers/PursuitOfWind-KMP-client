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
import io.github.esseckers.pursuitofwind.core.location.MyLocationIntent
import io.github.esseckers.pursuitofwind.core.location.MyLocationNotice
import io.github.esseckers.pursuitofwind.core.location.MyLocationNoticeBanner
import io.github.esseckers.pursuitofwind.core.map.CatalogView
import io.github.esseckers.pursuitofwind.core.map.CatalogViewSwitch
import io.github.esseckers.pursuitofwind.core.map.MapControls
import io.github.esseckers.pursuitofwind.core.map.SpotMap
import io.github.esseckers.pursuitofwind.core.map.SpotMapUi
import io.github.esseckers.pursuitofwind.core.map.rememberMapZoom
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
 * Every spot of the catalog on the map, the followed ones in another colour; a tap on a spot opens its screen. The map
 * keeps room at the bottom for "Add spots", its own credits and the notices over it: a catalog or followed spots that
 * could not be refreshed ([notice], with a retry), a base map that did not load, and what the rider has to know about
 * their position ([locationNotice]). Screen readers hear what the map
 * is and open each spot from it.
 */
@Composable
internal fun SpotsOnMap(
    shown: SpotMapUi,
    notice: RefreshNotice?,
    baseMapFailed: Boolean,
    locationNotice: MyLocationNotice?,
    map: SpotMap,
    onIntent: (SpotsIntent) -> Unit,
) {
    val description = stringResource(Res.string.spot_map_description)
    // One label per spot, made once for this map and language, not on every composition.
    val openTemplate = stringResource(Res.string.spot_map_open, NAME_MARK)
    val actions =
        remember(shown, openTemplate) {
            shown.markers.map { marker ->
                CustomAccessibilityAction(openTemplate.replace(NAME_MARK, marker.name)) {
                    onIntent(SpotsIntent.OpenSpot(marker.id))
                    true
                }
            }
        }
    var noticesHeight by remember { mutableIntStateOf(0) }
    val noticed = notice != null || baseMapFailed || locationNotice != null
    val covered = Sizes.fabClearance + if (noticed) with(LocalDensity.current) { noticesHeight.toDp() } else 0.dp
    val zoom = rememberMapZoom()
    val coveredPadding = PaddingValues(bottom = covered)
    Box(modifier = Modifier.fillMaxSize()) {
        map.Show(
            map = shown,
            covered = coveredPadding,
            zoom = zoom,
            onLongPress = {},
            onTap = {},
            onSpot = { onIntent(SpotsIntent.OpenSpot(it)) },
            onBaseMap = { onIntent(SpotsIntent.BaseMap(loaded = it)) },
            onCentered = { onIntent(SpotsIntent.Location(MyLocationIntent.Centered(found = it))) },
            modifier =
                Modifier.fillMaxSize().semantics {
                    contentDescription = description
                    customActions = actions
                },
        )
        MapControls(
            zoom = zoom,
            onMyLocation = { onIntent(SpotsIntent.Location(MyLocationIntent.Tap)) },
            covered = coveredPadding,
            tagPrefix = "myspots",
        )
        if (noticed) {
            MapNotices(
                notice = notice,
                baseMapFailed = baseMapFailed,
                locationNotice = locationNotice,
                onIntent = onIntent,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        .widthIn(max = Sizes.contentMaxWidth)
                        .padding(start = Spacing.m, end = Spacing.m, bottom = Sizes.fabClearance)
                        .onSizeChanged { noticesHeight = it.height },
            )
        }
    }
}

/** Over the map: the followed spots or catalog that could not be refreshed, a base map that did not load, and the rider's position. */
@Composable
private fun MapNotices(
    notice: RefreshNotice?,
    baseMapFailed: Boolean,
    locationNotice: MyLocationNotice?,
    onIntent: (SpotsIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
        locationNotice?.let {
            MyLocationNoticeBanner(notice = it, onIntent = { intent -> onIntent(SpotsIntent.Location(intent)) }, tagPrefix = "myspots")
        }
        notice?.let {
            RefreshNoticeBanner(
                notice = it,
                offline = Res.string.banner_spots_offline,
                failed = Res.string.banner_spots_failed,
                tagPrefix = "myspots",
                onRetry = { onIntent(SpotsIntent.Refresh) },
            )
        }
        if (baseMapFailed) {
            RefreshNoticeBanner(
                notice = RefreshNotice.OFFLINE,
                offline = Res.string.spot_map_offline,
                failed = Res.string.spot_map_offline,
                tagPrefix = "myspots.basemap",
                onRetry = { onIntent(SpotsIntent.RetryBaseMap) },
            )
        }
    }
}

/** Stands for a spot's name in a label made once for all the spots. */
private const val NAME_MARK = "\u0000"
