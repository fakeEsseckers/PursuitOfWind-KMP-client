package id.esseckers.pursuitofwind.core.map

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import id.esseckers.pursuitofwind.data.model.GeoPoint
import id.esseckers.pursuitofwind.engine.model.SpotId

/**
 * A map of spots, drawn from [SpotMapUi]. Android and iOS draw it with MapLibre ([MapLibreSpotMap]); tests bind one a
 * test can drive, since the map needs a GPU and its tiles come from the network. Each platform binds its own in Koin.
 */
internal interface SpotMap {
    /**
     * Shows [map]. [onTap] gets the place the rider tapped; a tap on a spot's marker goes to [onSpot] instead while the
     * spots can be picked ([SpotMapUi.pickable]), otherwise every tap is a tap on the map. [covered]
     * is the part of the map the screen draws over, kept clear for the map's own credits and controls.
     * The map tells [camera] where it looks as it moves, and goes where the screen sends it with it.
     * The screen's zoom buttons ([MapControls]) stay clear of it and press on [zoom], which the map follows, one
     * level per press; a preview has none. [onBaseMap] says whether the base map (streets, water, names) loaded;
     * without a connection it does not, and nothing shows. The map opens at [SpotMapUi.start], fitting
     * [MapCameraUi.fit] once it knows its size, and then belongs to the rider and [camera]: later states do not move it, but a
     * new [SpotMapUi.attempt] starts it over. While [SpotMapUi.position] is shown, the map draws the rider's position; while it
     * asks to be [MyPositionUi.centering], the camera goes to the rider once the position is known and [onCentered] says
     * so (`true`), or says there is none (`false`) after a short wait.
     *
     * A [SpotMapUi.preview] is a picture: no gestures, no controls, no position, nothing to tap; only the map's credits
     * stay, unless it is too small for them ([SpotMapUi.credits]), and only [onBaseMap] is answered. Its
     * [SpotMapUi.wind] streams over the map, under the pin's shore ([WindStreams]). The caller gives it its size, the
     * click that goes with it and the wind in words ([MapPreview]).
     */
    @Composable
    fun Show(
        map: SpotMapUi,
        covered: PaddingValues,
        zoom: MapZoom,
        camera: MapCamera,
        onTap: (GeoPoint) -> Unit,
        onSpot: (SpotId) -> Unit,
        onBaseMap: (loaded: Boolean) -> Unit,
        onCentered: (found: Boolean) -> Unit,
        modifier: Modifier,
    )
}
