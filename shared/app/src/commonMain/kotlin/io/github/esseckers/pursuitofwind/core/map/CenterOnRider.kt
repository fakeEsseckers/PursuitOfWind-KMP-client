package io.github.esseckers.pursuitofwind.core.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.withTimeoutOrNull
import org.maplibre.compose.camera.CameraMoveReason
import org.maplibre.compose.camera.CameraUpdate
import org.maplibre.compose.location.LocationState
import org.maplibre.compose.location.LocationTrackingStatus
import org.maplibre.compose.location.LocationUnavailableReason
import org.maplibre.compose.map.MapState
import org.maplibre.spatialk.geojson.Position
import kotlin.time.Duration.Companion.seconds

/** How long a request to go to the rider waits for a position before it says there is none. */
internal val POSITION_WAIT = 12.seconds

/**
 * Waits for the rider's position and, if it comes in time, calls [moveTo] once, then [report]s once: `true` when the
 * camera went there, `false` when it did not (no position within [POSITION_WAIT], location services off, or the rider moved the
 * map themselves meanwhile). The last case only ends a request the map made on its own ([byRider] false, the map
 * opened): the rider's own tap on the button is their wish and is not dropped by a gesture. [gestures] emits each time
 * the rider moves the camera by hand.
 */
internal suspend fun centerOnRider(
    readings: Flow<PositionReading>,
    gestures: Flow<Unit>,
    byRider: Boolean,
    moveTo: suspend (Position) -> Unit,
    report: (found: Boolean) -> Unit,
) {
    val first =
        withTimeoutOrNull(POSITION_WAIT) {
            val moves: Flow<PositionReading?> = if (byRider) emptyFlow() else gestures.map { null }
            merge(readings, moves).first()
        }
    val fix = first as? PositionReading.Fix
    if (fix != null) moveTo(fix.position)
    report(fix != null)
}

/**
 * The thin shell over [centerOnRider] for a [MapState]: while [centering], the camera goes to the rider's position,
 * no further out than it was ([MapCameraUi.MY_POSITION_ZOOM]), and [onCentered] hears the outcome once. The screen
 * clears [centering] when it hears back, so a request is answered once however often the map is composed again.
 */
@Composable
internal fun CenterOnRider(
    state: MapState,
    location: LocationState,
    centering: Boolean,
    byRider: Boolean,
    onCentered: (found: Boolean) -> Unit,
) {
    val report by rememberUpdatedState(onCentered)
    // A tap on the button while the map's own request still waits starts the wait again, as the rider's.
    LaunchedEffect(centering, byRider) {
        if (!centering) return@LaunchedEffect
        val readings =
            snapshotFlow { location.lastLocation to location.status }.mapNotNull { (last, status) ->
                when {
                    last != null -> {
                        PositionReading.Fix(last.position)
                    }

                    // Only "location services are off" ends the wait: the other reasons (a permission the library
                    // has not seen yet, a position that is late) are given the time to pass.
                    (status as? LocationTrackingStatus.Unavailable)?.reason is LocationUnavailableReason.ServicesDisabled -> {
                        PositionReading.ServicesOff
                    }

                    else -> {
                        null
                    }
                }
            }
        val gestures =
            snapshotFlow { state.isCameraMoving && state.cameraMoveReason is CameraMoveReason.Gesture }
                .filter { it }
                .map { }
        centerOnRider(
            readings = readings,
            gestures = gestures,
            byRider = byRider,
            moveTo = { position ->
                state.awaitViewport()
                val zoom = maxOf(state.cameraPosition.zoom, MapCameraUi.MY_POSITION_ZOOM)
                state.animateCamera(CameraUpdate(center = position, zoom = zoom))
            },
            report = { found -> report(found) },
        )
    }
}
