package io.github.esseckers.pursuitofwind.feature.spotmap.presentation.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import io.github.esseckers.pursuitofwind.core.designsystem.component.RefreshNoticeBanner
import io.github.esseckers.pursuitofwind.core.designsystem.component.ScreenTopBar
import io.github.esseckers.pursuitofwind.core.designsystem.component.contentEndInsets
import io.github.esseckers.pursuitofwind.core.designsystem.component.screenInsets
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Sizes
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Spacing
import io.github.esseckers.pursuitofwind.core.location.MyLocationIntent
import io.github.esseckers.pursuitofwind.core.location.MyLocationNoticeBanner
import io.github.esseckers.pursuitofwind.core.map.CenterPin
import io.github.esseckers.pursuitofwind.core.map.MapCamera
import io.github.esseckers.pursuitofwind.core.map.MapControls
import io.github.esseckers.pursuitofwind.core.map.SpotMap
import io.github.esseckers.pursuitofwind.core.map.SpotMapUi
import io.github.esseckers.pursuitofwind.core.map.rememberMapCamera
import io.github.esseckers.pursuitofwind.core.map.rememberMapZoom
import io.github.esseckers.pursuitofwind.core.refresh.RefreshNotice
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.action_back
import io.github.esseckers.pursuitofwind.core.resources.banner_spots_failed
import io.github.esseckers.pursuitofwind.core.resources.banner_spots_offline
import io.github.esseckers.pursuitofwind.core.resources.place_source_coordinates
import io.github.esseckers.pursuitofwind.core.resources.place_source_map
import io.github.esseckers.pursuitofwind.core.resources.spot_map_description
import io.github.esseckers.pursuitofwind.core.resources.spot_map_loading
import io.github.esseckers.pursuitofwind.core.resources.spot_map_offline
import io.github.esseckers.pursuitofwind.core.resources.spot_map_select
import io.github.esseckers.pursuitofwind.core.resources.spot_map_title
import io.github.esseckers.pursuitofwind.core.resources.spot_map_title_edit
import io.github.esseckers.pursuitofwind.core.resources.spot_map_title_new
import io.github.esseckers.pursuitofwind.core.ui.Compass
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.PlaceSource
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapIntent
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapPanel
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapState
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapTitle
import org.jetbrains.compose.resources.stringResource

/**
 * The map of spots with the panel under it that says what to do next, or, for a rider who says where the spot is by
 * coordinates, a page without the big map ([PlaceByTextPane]). Stateless; `SpotMapRoute` connects it to its ViewModel. [map]
 * draws the map, MapLibre on a phone and a scripted one in tests, and [camera] is where it looks.
 *
 * The bar has no "Refresh": the spots are fetched when the screen opens, and the notice of a fetch that failed has its
 * own "Retry".
 */
@Composable
internal fun SpotMapScreen(
    state: SpotMapState,
    map: SpotMap,
    onIntent: (SpotMapIntent) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    camera: MapCamera = rememberMapCamera(),
) {
    val title =
        when (state.title) {
            SpotMapTitle.ADD -> Res.string.spot_map_title_new
            SpotMapTitle.CHANGE -> Res.string.spot_map_title_edit
            SpotMapTitle.BROWSE -> Res.string.spot_map_title
        }
    Scaffold(
        modifier = modifier,
        topBar = {
            ScreenTopBar(
                title = stringResource(title),
                backLabel = stringResource(Res.string.action_back),
                onBack = onBack,
            )
        },
        contentWindowInsets = screenInsets(),
    ) { padding ->
        // The keyboard pushes the content up, so what is being typed stays in sight.
        Column(modifier = Modifier.fillMaxSize().padding(padding).imePadding(), horizontalAlignment = Alignment.CenterHorizontally) {
            val shown = state.map
            val panel = state.panel
            if (shown == null) {
                Loading()
            } else {
                if (panel is SpotMapPanel.Place) PlaceSourceChoice(panel, onIntent)
                if (panel is SpotMapPanel.PlaceByText) {
                    PlaceByTextPane(panel, state.progress, map, state.baseMapFailed, onIntent)
                } else {
                    // The same map through the steps on it: it does not load again, nor jump.
                    MapWithPanel(state = state, shown = shown, map = map, camera = camera, onIntent = onIntent)
                }
            }
        }
    }
}

/** The two ways to say where a spot is, one of them chosen. */
@Composable
private fun PlaceSourceChoice(
    panel: SpotMapPanel.Place,
    onIntent: (SpotMapIntent) -> Unit,
) {
    val chosen = if (panel is SpotMapPanel.PlaceByText) PlaceSource.COORDINATES else PlaceSource.MAP
    // With a large font the words need the room of the check mark: the filled half says which one is chosen, too.
    val marked = LocalDensity.current.fontScale <= SIDE_BY_SIDE_MAX_FONT_SCALE
    SingleChoiceSegmentedButtonRow(
        modifier =
            Modifier
                .widthIn(max = Sizes.contentMaxWidth)
                .fillMaxWidth()
                .padding(start = Spacing.m, end = Spacing.m, bottom = Spacing.s)
                .testTag("spotmap.source"),
    ) {
        PlaceSource.entries.forEachIndexed { index, source ->
            val label = if (source == PlaceSource.MAP) Res.string.place_source_map else Res.string.place_source_coordinates
            SegmentedButton(
                selected = source == chosen,
                onClick = { onIntent(SpotMapIntent.ChooseSource(source)) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = PlaceSource.entries.size),
                icon = { if (marked) SegmentedButtonDefaults.Icon(source == chosen) },
                modifier = Modifier.testTag("spotmap.source.$source"),
            ) {
                val style = MaterialTheme.typography.labelLarge
                Text(
                    text = stringResource(label),
                    style = style,
                    // One line that shrinks as far as it must, rather than a word cut in two.
                    maxLines = 1,
                    autoSize = TextAutoSize.StepBased(minFontSize = style.fontSize / 2, maxFontSize = style.fontSize),
                )
            }
        }
    }
}

/**
 * The map under the notice and the panel. The panel takes at most part of the map's height, so the map stays there to
 * move and tap; a taller panel (a large font, a phone on its side) scrolls. The map keeps its credits above the panel.
 *
 * What a tap means follows from the panel: it brings a place under the pin, says where the water is, or picks a spot.
 * Screen readers get the same from the map's actions, except the place, which they give by coordinates.
 */
@Composable
private fun MapWithPanel(
    state: SpotMapState,
    shown: SpotMapUi,
    map: SpotMap,
    camera: MapCamera,
    onIntent: (SpotMapIntent) -> Unit,
) {
    val panel = state.panel
    val placing = panel as? SpotMapPanel.PlaceOnMap
    // Where the map opens, for as long as it is this map: back from the coordinates, where the rider had moved it.
    val start = remember(shown.attempt) { camera.view?.takeIf { placing != null && placing.pin == null } ?: shown.start }
    LaunchedEffect(placing != null) {
        // Back to a place that was chosen: the pin that stands still has to stand on it again.
        placing?.pin?.let { camera.moveTo(it) }
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        var panelHeight by remember { mutableIntStateOf(0) }
        val covered = PaddingValues(bottom = with(LocalDensity.current) { panelHeight.toDp() })
        val zoom = rememberMapZoom()
        val description = stringResource(Res.string.spot_map_description)
        val actions = mapActions(state, shown, onIntent)
        map.Show(
            map = shown.copy(start = start),
            covered = covered,
            zoom = zoom,
            camera = camera,
            onTap = {
                if (placing != null) {
                    // The rider says where to look: a position that comes late must not take the map away from there.
                    onIntent(SpotMapIntent.Location(MyLocationIntent.Centered(found = true)))
                    camera.moveTo(it)
                } else {
                    onIntent(SpotMapIntent.TapWater(it))
                }
            },
            onSpot = { onIntent(SpotMapIntent.SelectSpot(it)) },
            onBaseMap = { onIntent(SpotMapIntent.BaseMap(loaded = it)) },
            onCentered = { onIntent(SpotMapIntent.Location(MyLocationIntent.Centered(found = it))) },
            modifier =
                Modifier.fillMaxSize().semantics {
                    contentDescription = description
                    customActions = actions
                },
        )
        if (placing != null) CenterPin(covered = covered, modifier = Modifier.testTag("spotmap.pin"))
        // Once the spot has its place, the map stays on it: no way off to the rider's own position.
        if (placing != null || shown.pickable) {
            MapControls(
                zoom = zoom,
                onMyLocation = { onIntent(SpotMapIntent.Location(MyLocationIntent.Tap)) },
                covered = covered,
                tagPrefix = "spotmap",
            )
        }
        Bottom(
            state = state,
            camera = camera,
            onIntent = onIntent,
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .heightIn(max = maxHeight * PANEL_MAX_SHARE)
                    .onSizeChanged { panelHeight = it.height },
        )
    }
}

/** What a screen reader can do on the map: pick one of the spots, or say which way the water is. */
@Composable
private fun mapActions(
    state: SpotMapState,
    shown: SpotMapUi,
    onIntent: (SpotMapIntent) -> Unit,
): List<CustomAccessibilityAction> =
    when {
        shown.pickable -> {
            shown.markers.map { marker ->
                action(stringResource(Res.string.spot_map_select, marker.name)) { onIntent(SpotMapIntent.SelectSpot(marker.id)) }
            }
        }

        state.panel is SpotMapPanel.Water -> {
            Compass.entries.map { side -> action(stringResource(waterLabel(side))) { onIntent(SpotMapIntent.ChooseWater(side)) } }
        }

        else -> {
            emptyList()
        }
    }

private fun action(
    label: String,
    onAction: () -> Unit,
): CustomAccessibilityAction =
    CustomAccessibilityAction(label) {
        onAction()
        true
    }

/**
 * What says the map may be missing or old, and the panel, over the bottom of the map; [modifier] caps their height, and
 * they scroll within it.
 */
@Composable
private fun Bottom(
    state: SpotMapState,
    camera: MapCamera,
    onIntent: (SpotMapIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .widthIn(max = Sizes.contentMaxWidth)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .windowInsetsPadding(contentEndInsets())
                .padding(Spacing.m)
                .testTag("spotmap.bottom"),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        if (state.baseMapFailed) {
            RefreshNoticeBanner(
                notice = RefreshNotice.OFFLINE,
                offline = Res.string.spot_map_offline,
                failed = Res.string.spot_map_offline,
                tagPrefix = "spotmap.basemap",
                onRetry = { onIntent(SpotMapIntent.RetryBaseMap) },
            )
        }
        state.locationNotice?.let {
            MyLocationNoticeBanner(notice = it, onIntent = { intent -> onIntent(SpotMapIntent.Location(intent)) }, tagPrefix = "spotmap")
        }
        state.notice?.let {
            RefreshNoticeBanner(
                notice = it,
                offline = Res.string.banner_spots_offline,
                failed = Res.string.banner_spots_failed,
                tagPrefix = "spotmap",
                onRetry = { onIntent(SpotMapIntent.Refresh) },
            )
        }
        state.panel?.let { SpotMapPanelCard(panel = it, progress = state.progress, camera = camera, onIntent = onIntent) }
    }
}

@Composable
private fun Loading() {
    val description = stringResource(Res.string.spot_map_loading)
    Box(
        modifier = Modifier.fillMaxSize().semantics { contentDescription = description }.testTag("spotmap.loading"),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator()
    }
}

/** How much of the map's height the notice and the panel may take. */
private const val PANEL_MAX_SHARE = 0.6f
