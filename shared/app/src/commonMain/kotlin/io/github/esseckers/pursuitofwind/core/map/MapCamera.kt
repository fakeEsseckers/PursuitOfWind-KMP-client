package io.github.esseckers.pursuitofwind.core.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * A screen's hold on the camera of its map: where the map looks now ([view]) and a way to send it somewhere ([moveTo]).
 * Like a scroll state it is ephemeral UI behaviour the screen creates ([rememberMapCamera]) and hands to the map
 * ([SpotMap.Show]); what the rider decides with it (a place chosen under the pin) goes to the ViewModel, the panning
 * does not.
 */
@Stable
internal class MapCamera {
    private val requests = MutableSharedFlow<Move>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /**
     * What is at the middle of the part of the map the screen does not cover, and how far in, frame by frame while the map moves.
     * Null until a map has said it; it keeps the last answer while no map is on screen. Written by the map.
     */
    var view: MapCameraUi? by mutableStateOf(null)

    /** Where to go, for the map on screen; one asked for while none is there is dropped. */
    val moves: Flow<Move> get() = requests

    /** Sends the camera to [point], no further out than [minZoom] and never further out than it is. */
    fun moveTo(
        point: GeoPoint,
        minZoom: Double = 0.0,
    ) {
        requests.tryEmit(Move(point, minZoom))
    }

    data class Move(
        val point: GeoPoint,
        val minZoom: Double,
    )
}

@Composable
internal fun rememberMapCamera(): MapCamera = remember { MapCamera() }
