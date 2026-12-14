package io.github.esseckers.pursuitofwind.core.map

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/**
 * What the zoom buttons ask of a map: one level in or out per press. Like a scroll state it is ephemeral UI behaviour
 * the screen creates ([rememberMapZoom]) and hands to both the buttons ([MapControls]) and the map ([SpotMap.Show]),
 * so it never goes through a ViewModel. A press is heard only by a map that is on screen to collect [steps]; one
 * pressed before that is dropped, not kept for later.
 */
@Stable
internal class MapZoom {
    private val requests = MutableSharedFlow<Int>(extraBufferCapacity = BUFFER, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Each press as a step: [IN] or [OUT]. */
    val steps: Flow<Int> get() = requests

    fun zoomIn() {
        requests.tryEmit(IN)
    }

    fun zoomOut() {
        requests.tryEmit(OUT)
    }

    companion object {
        /** A press that zooms in, in levels. */
        const val IN = 1

        /** A press that zooms out, in levels. */
        const val OUT = -1

        private const val BUFFER = 16
    }
}

@Composable
internal fun rememberMapZoom(): MapZoom = remember { MapZoom() }

/**
 * Where the camera zooms to for each press, as MapLibre's own zoom buttons did: successive presses in one direction
 * step from the target of the animation still in flight, so three quick presses are three levels and not three
 * restarts from the camera mid-flight. A press the other way, or after a gesture ([gesture]), steps from the camera:
 * the engine may have clamped the earlier target, and a gesture moves the camera elsewhere.
 */
internal class ZoomPlan {
    private var flight: Flight? = null

    private val Int.isIn: Boolean get() = this > 0

    /** Starts a move of [step] levels from the camera at [cameraZoom]; the camera goes to the flight's [Flight.target]. */
    fun begin(
        step: Int,
        cameraZoom: Double,
    ): Flight {
        val from = flight?.takeIf { it.step.isIn == step.isIn }?.target ?: cameraZoom
        return Flight(step, from + step).also { flight = it }
    }

    /** The camera stopped (or the move was cut short) for [done]; only the latest flight clears the plan. */
    fun end(done: Flight) {
        if (flight === done) flight = null
    }

    /** The rider moved the map by hand: the next press steps from where the camera is. */
    fun gesture() {
        flight = null
    }

    class Flight(
        val step: Int,
        val target: Double,
    )
}
