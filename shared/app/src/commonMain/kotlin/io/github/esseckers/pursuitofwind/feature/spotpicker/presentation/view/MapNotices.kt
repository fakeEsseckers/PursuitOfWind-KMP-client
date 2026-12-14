package io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.esseckers.pursuitofwind.core.designsystem.component.RefreshNoticeBanner
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Sizes
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Spacing
import io.github.esseckers.pursuitofwind.core.location.MyLocationIntent
import io.github.esseckers.pursuitofwind.core.location.MyLocationNotice
import io.github.esseckers.pursuitofwind.core.location.MyLocationNoticeBanner
import io.github.esseckers.pursuitofwind.core.map.MapControls
import io.github.esseckers.pursuitofwind.core.map.SpotMap
import io.github.esseckers.pursuitofwind.core.map.SpotMapUi
import io.github.esseckers.pursuitofwind.core.map.rememberMapZoom
import io.github.esseckers.pursuitofwind.core.refresh.RefreshNotice
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.banner_spots_failed
import io.github.esseckers.pursuitofwind.core.resources.banner_spots_offline
import io.github.esseckers.pursuitofwind.core.resources.spot_map_description
import io.github.esseckers.pursuitofwind.core.resources.spot_map_offline
import io.github.esseckers.pursuitofwind.core.resources.spot_map_select
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.model.PickSpotUi
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.model.SpotPickerIntent
import org.jetbrains.compose.resources.stringResource

/**
 * What the panel under the map says first: a catalog that did not refresh ([catalog]), a base map that failed, and
 * what the rider has to know about their position ([location]).
 */
internal data class MapNotices(
    val catalog: RefreshNotice?,
    val baseMapFailed: Boolean,
    val location: MyLocationNotice? = null,
) {
    /** Whether any notice is to be said; with none, and no spot picked, the panel is not there. */
    val hasAny: Boolean get() = catalog != null || baseMapFailed || location != null
}

/**
 * The catalog on the map, with what was picked on it under the map as in the list ([spot]): a tap on a spot picks it,
 * a tap beside the spots puts it away. The panel takes at most part of the map's height, so the map stays there to
 * look at, and the map keeps its credits above it. The panel stays [bottomClear] above the bottom: the room that the
 * floating buttons and the navigation bar take, which the map draws under. Screen readers hear what the map is and can
 * pick each spot on it.
 */
@Composable
internal fun SpotsOnMap(
    shown: SpotMapUi,
    spot: PickSpotUi?,
    notices: MapNotices,
    map: SpotMap,
    bottomClear: Dp,
    onIntent: (SpotPickerIntent) -> Unit,
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        var panelHeight by remember { mutableIntStateOf(0) }
        // With nothing to say the panel is not composed, so it covers nothing; its last height must not linger.
        val covered =
            PaddingValues(
                bottom =
                    (if (notices.hasAny || spot != null) with(LocalDensity.current) { panelHeight.toDp() } else 0.dp) + bottomClear,
            )
        val zoom = rememberMapZoom()
        val description = stringResource(Res.string.spot_map_description)
        // One label per spot, made once for this map and language, not on every composition.
        val selectTemplate = stringResource(Res.string.spot_map_select, NAME_MARK)
        val actions =
            remember(shown, selectTemplate) {
                shown.markers.map { marker ->
                    CustomAccessibilityAction(selectTemplate.replace(NAME_MARK, marker.name)) {
                        onIntent(SpotPickerIntent.PickOnMap(marker.id))
                        true
                    }
                }
            }
        map.Show(
            map = shown,
            covered = covered,
            zoom = zoom,
            onLongPress = {},
            onTap = { onIntent(SpotPickerIntent.TapMap) },
            onSpot = { onIntent(SpotPickerIntent.PickOnMap(it)) },
            onBaseMap = { onIntent(SpotPickerIntent.BaseMap(loaded = it)) },
            onCentered = { onIntent(SpotPickerIntent.Location(MyLocationIntent.Centered(found = it))) },
            modifier =
                Modifier.fillMaxSize().semantics {
                    contentDescription = description
                    customActions = actions
                },
        )
        MapControls(
            zoom = zoom,
            onMyLocation = { onIntent(SpotPickerIntent.Location(MyLocationIntent.Tap)) },
            covered = covered,
            tagPrefix = "spots",
        )
        if (notices.hasAny || spot != null) {
            MapPanel(
                spot = spot,
                notices = notices,
                onIntent = onIntent,
                modifier =
                    Modifier
                        .align(Alignment.BottomCenter)
                        // The room for the button is outside the cap, so it never takes the panel's own room.
                        .padding(bottom = bottomClear)
                        .heightIn(max = maxHeight * PANEL_MAX_SHARE)
                        .onSizeChanged { panelHeight = it.height },
            )
        }
    }
}

/**
 * Under the map: a catalog that did not refresh and a base map that did not load, then the spot picked on it. Screen readers
 * hear the spot once it is picked. The caller composes the panel only when it has something to say.
 */
@Composable
private fun MapPanel(
    spot: PickSpotUi?,
    notices: MapNotices,
    onIntent: (SpotPickerIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .widthIn(max = Sizes.contentMaxWidth)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(Spacing.m)
                .testTag("spots.mapPanel"),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        notices.location?.let {
            MyLocationNoticeBanner(notice = it, onIntent = { intent -> onIntent(SpotPickerIntent.Location(intent)) }, tagPrefix = "spots")
        }
        notices.catalog?.let {
            RefreshNoticeBanner(
                notice = it,
                offline = Res.string.banner_spots_offline,
                failed = Res.string.banner_spots_failed,
                tagPrefix = "spots",
                onRetry = { onIntent(SpotPickerIntent.Refresh) },
            )
        }
        if (notices.baseMapFailed) {
            RefreshNoticeBanner(
                notice = RefreshNotice.OFFLINE,
                offline = Res.string.spot_map_offline,
                failed = Res.string.spot_map_offline,
                tagPrefix = "spots.basemap",
                onRetry = { onIntent(SpotPickerIntent.RetryBaseMap) },
            )
        }
        if (spot != null) {
            Box(modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                SpotRow(
                    spot = spot,
                    onToggle = { onIntent(SpotPickerIntent.Toggle(spot.id)) },
                    onDrive = { step -> onIntent(SpotPickerIntent.ChangeDrive(spot.id, step)) },
                    onCopy = { onIntent(SpotPickerIntent.CopyCoordinates(spot.id)) },
                )
            }
        }
    }
}

/** How much of the map's height the panel may take. */
private const val PANEL_MAX_SHARE = 0.6f

/** Stands for a spot's name in a label made once for all the spots. */
private const val NAME_MARK = "\u0000"
