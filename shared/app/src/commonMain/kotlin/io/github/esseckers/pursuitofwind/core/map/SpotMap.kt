package io.github.esseckers.pursuitofwind.core.map

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.engine.model.SpotId

/**
 * A map of spots, drawn from [SpotMapUi]. Android and iOS draw it with MapLibre ([MapLibreSpotMap]); tests bind one a
 * test can drive, since the map needs a GPU and its tiles come from the network. Each platform binds its own in Koin.
 */
internal interface SpotMap {
    /**
     * Shows [map]. [onLongPress] and [onTap] get the place the rider pressed; a tap on a spot's marker goes to
     * [onSpot] instead, unless a spot is being placed ([SpotMapUi.pin]): then every tap is a tap on the map. [covered]
     * is the part of the map the screen draws over, kept clear for the map's own credits and controls.
     * The screen's zoom buttons ([MapControls]) lie in what is left and press on [zoom], which the map follows, one
     * level per press; a preview has none. [onBaseMap] says whether the base map (streets, water, names) loaded;
     * without a connection it does not, and nothing shows. The map opens at [SpotMapUi.start], fitting
     * [MapCameraUi.fit] once it knows its size, and then belongs to the rider: later states do not move it, but a
     * new [SpotMapUi.attempt] starts it over. While [SpotMapUi.position] is shown, the map draws the rider's position; while it
     * asks to be [MyPositionUi.centering], the camera goes to the rider once the position is known and [onCentered] says
     * so (`true`), or says there is none (`false`) after a short wait.
     *
     * A [SpotMapUi.preview] is a picture: no gestures, no controls, no position, nothing to tap; only the map's credits
     * stay, and only [onBaseMap] is answered. The caller gives it its size and the click that goes with it.
     */
    @Composable
    fun Show(
        map: SpotMapUi,
        covered: PaddingValues,
        zoom: MapZoom,
        onLongPress: (GeoPoint) -> Unit,
        onTap: (GeoPoint) -> Unit,
        onSpot: (SpotId) -> Unit,
        onBaseMap: (loaded: Boolean) -> Unit,
        onCentered: (found: Boolean) -> Unit,
        modifier: Modifier,
    )
}
