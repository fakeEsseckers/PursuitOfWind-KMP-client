package io.github.esseckers.pursuitofwind.core.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import org.maplibre.compose.camera.CameraAnimation
import org.maplibre.compose.camera.CameraMoveReason
import org.maplibre.compose.camera.CameraUpdate
import org.maplibre.compose.map.MapState

/**
 * The thin shell over [ZoomPlan] for a [MapState]: each press on [zoom] eases the camera one level, from where the
 * plan says. Not covered by tests, which cannot run MapLibre.
 */
@Composable
internal fun ZoomOnSteps(
    state: MapState,
    zoom: MapZoom,
) {
    val plan = remember(state) { ZoomPlan() }
    LaunchedEffect(state, plan) {
        snapshotFlow { state.isCameraMoving && state.cameraMoveReason is CameraMoveReason.Gesture }
            .filter { it }
            .collect { plan.gesture() }
    }
    LaunchedEffect(state, plan, zoom) {
        zoom.steps.collect { step ->
            val flight = plan.begin(step, state.cameraPosition.zoom)
            // Each press runs on its own, so the next one is heard while this one eases; a later one replaces it.
            launch {
                try {
                    state.animateCamera(CameraUpdate(zoom = flight.target), CameraAnimation.Ease.Standard)
                } finally {
                    plan.end(flight)
                }
            }
        }
    }
}
