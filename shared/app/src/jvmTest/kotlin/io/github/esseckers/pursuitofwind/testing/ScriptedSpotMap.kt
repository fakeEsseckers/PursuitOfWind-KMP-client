package io.github.esseckers.pursuitofwind.testing

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import io.github.esseckers.pursuitofwind.core.map.MapCamera
import io.github.esseckers.pursuitofwind.core.map.MapCameraUi
import io.github.esseckers.pursuitofwind.core.map.MapZoom
import io.github.esseckers.pursuitofwind.core.map.SpotMap
import io.github.esseckers.pursuitofwind.core.map.SpotMapUi
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.engine.model.SpotId

/**
 * The map in tests, where MapLibre cannot run: an empty box tagged `map` that keeps what it was last asked to draw
 * ([shown]), how much of it the screen covers ([covered]), the zoom steps it was asked for ([zoomSteps]) and the places it
 * was sent to ([moves]), and lets a test move it, tap it and pick spots as a rider would, say whether the base map loaded
 * and answer a request to go to the rider. Call those on the UI thread (`runOnIdle`). Unlike the real map it says where it
 * looks only once the test moves it ([lookAt]).
 * A preview ([SpotMapUi.preview]) is tagged `map.preview` instead and
 * keeps what it was asked to draw apart ([preview]), so it never overwrites the full map's state or callbacks. Like the
 * platform view it stands for, the preview takes every pointer event and consumes it: a click that only a parent could
 * hear never arrives, so a screen has to put its click target over the map, not under it.
 */
internal class ScriptedSpotMap : SpotMap {
    var shown: SpotMapUi? = null
        private set
    var covered: PaddingValues? = null
        private set

    /** What the preview of a spot was last asked to draw. */
    var preview: SpotMapUi? = null
        private set
    private var previewOnBaseMap: (Boolean) -> Unit = {}
    private val zoomed = mutableListOf<Int>()

    /** The zoom steps the full map was asked for, in order: [MapZoom.IN] or [MapZoom.OUT] for each press. */
    val zoomSteps: List<Int> get() = zoomed.toList()

    /** Where the screen sent the camera, in order. */
    val moves: List<GeoPoint> get() = moved.toList()

    private val moved = mutableListOf<GeoPoint>()
    private var camera: MapCamera? = null
    private var onTap: (GeoPoint) -> Unit = {}
    private var onSpot: (SpotId) -> Unit = {}
    private var onBaseMap: (Boolean) -> Unit = {}
    private var onCentered: (Boolean) -> Unit = {}

    @Composable
    override fun Show(
        map: SpotMapUi,
        covered: PaddingValues,
        zoom: MapZoom,
        camera: MapCamera,
        onTap: (GeoPoint) -> Unit,
        onSpot: (SpotId) -> Unit,
        onBaseMap: (loaded: Boolean) -> Unit,
        onCentered: (found: Boolean) -> Unit,
        modifier: Modifier,
    ) {
        if (map.preview) {
            SideEffect {
                preview = map
                previewOnBaseMap = onBaseMap
            }
            Box(
                modifier =
                    modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) awaitPointerEvent().changes.forEach { it.consume() }
                            }
                        }.testTag("map.preview"),
            )
            return
        }
        LaunchedEffect(zoom) { zoom.steps.collect { zoomed += it } }
        LaunchedEffect(camera) { camera.moves.collect { moved += it.point } }
        SideEffect {
            shown = map
            this.covered = covered
            this.camera = camera
            this.onTap = onTap
            this.onSpot = onSpot
            this.onBaseMap = onBaseMap
            this.onCentered = onCentered
        }
        Box(modifier = modifier.fillMaxSize().testTag("map"))
    }

    /** The rider moved the map until [point] was in the middle, at [zoom]. */
    fun lookAt(
        point: GeoPoint,
        zoom: Double = MapCameraUi.SPOT_ZOOM,
    ) {
        checkNotNull(camera) { "The map is not on screen" }.view = MapCameraUi(point, zoom)
    }

    fun tap(point: GeoPoint) = onTap(point)

    fun tapSpot(spotId: SpotId) = onSpot(spotId)

    fun baseMap(loaded: Boolean) = onBaseMap(loaded)

    /** The preview's base map loaded or failed. */
    fun previewBaseMap(loaded: Boolean) = previewOnBaseMap(loaded)

    /** The real map's answer to a request to go to the rider: it went there ([found]), or the phone has no position. */
    fun centered(found: Boolean) = onCentered(found)
}
