package io.github.esseckers.pursuitofwind.core.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collectLatest
import org.maplibre.compose.camera.CameraUpdate
import org.maplibre.compose.map.MapState

/**
 * The thin shell between [camera] and a [MapState]. The library counts the covered part of the map (`viewportInsets`) as
 * padding, so the camera's centre is the middle of the free part. Not covered by tests, which cannot run MapLibre.
 */
@Composable
internal fun FollowCamera(
    state: MapState,
    camera: MapCamera,
) {
    LaunchedEffect(state, camera) {
        // The rendered camera follows a gesture as it happens; the camera position only once it stops.
        snapshotFlow { state.viewport?.cameraPosition ?: state.cameraPosition }
            .collect { camera.view = MapCameraUi(it.center.toGeoPoint(), it.zoom) }
    }
    LaunchedEffect(state, camera) {
        camera.moves.collectLatest { move ->
            state.awaitViewport()
            state.animateCamera(CameraUpdate(center = move.point.toPosition(), zoom = maxOf(state.cameraPosition.zoom, move.minZoom)))
        }
    }
}
