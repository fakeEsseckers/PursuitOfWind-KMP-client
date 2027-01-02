package id.esseckers.pursuitofwind.core.map

import id.esseckers.pursuitofwind.data.model.GeoPoint
import id.esseckers.pursuitofwind.engine.model.Bearing
import id.esseckers.pursuitofwind.engine.model.ShoreSectors
import id.esseckers.pursuitofwind.engine.model.SpotId
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log2

/**
 * What a [SpotMap] draws: the rider's spots, and while the rider places a spot, its [pin], an arrow towards its
 * [water] and the [sectors] that follow from it. The map opens at [start]; each [attempt] loads the base map again.
 * [position] is the rider's own position on it. While the spots are [pickable] a tap on one picks it. A [preview] is a
 * picture of one place: the pin of that spot with its water, and nothing to press, drag or ask. [dark] draws the base map
 * in dark colors, for a picture inside a dark screen; a map the rider reads stays light in both themes. Without [credits]
 * the picture does not name the map's sources: for a thumbnail that leads to a larger map, which names them. The [wind]
 * of a picture streams over it, with north up.
 */
internal data class SpotMapUi(
    val markers: List<SpotMarkerUi> = emptyList(),
    val pin: GeoPoint? = null,
    val water: Bearing? = null,
    val sectors: ShoreSectors? = null,
    val start: MapCameraUi = MapCameraUi.WORLD,
    val attempt: Int = 0,
    val position: MyPositionUi = MyPositionUi(),
    val pickable: Boolean = false,
    val preview: Boolean = false,
    val dark: Boolean = false,
    val credits: Boolean = true,
    val wind: MapWindUi? = null,
)

/**
 * The rider's own position on the map: whether it is [shown] (the system lets the app read it, so the map draws the
 * rider's dot and follows the position), and whether the camera still has to go there ([centering]), at the rider's own
 * request ([byRider], their tap on the button) or on the map's own (it just opened: the rider's gestures win). The request is
 * answered once: the map says it went, or that there is no position ([SpotMap.Show]'s `onCentered`), and the screen
 * clears it. The position is read by the map, on the device, and never leaves it.
 */
internal data class MyPositionUi(
    val shown: Boolean = false,
    val centering: Boolean = false,
    val byRider: Boolean = false,
)

/** One of the rider's spots on the map; the [selected] one stands out. */
internal data class SpotMarkerUi(
    val id: SpotId,
    val name: String,
    val location: GeoPoint,
    val selected: Boolean,
)

/**
 * Where the map looks: its [center] and how far in, from 0 (the whole world) to about 20 (a street). A map that opens
 * here moves, once it knows its size, to bring all of [fit] into sight, no closer than a [REGION_ZOOM] region.
 */
internal data class MapCameraUi(
    val center: GeoPoint,
    val zoom: Double,
    val fit: List<GeoPoint> = emptyList(),
) {
    companion object {
        /** The whole world, for a rider with no spots to start from. */
        val WORLD: MapCameraUi = MapCameraUi(GeoPoint(latitude = 30.0, longitude = 10.0), zoom = 1.5)

        /** Close enough to see a beach and the water by it. */
        const val SPOT_ZOOM: Double = 13.0

        /** A region around one of the rider's spots. */
        const val REGION_ZOOM: Double = 8.0

        /**
         * How far in the camera goes to the rider: a phone shows about 4 km across in the tropics and less further
         * from the equator, the beach the rider is at and the ones next to it. Each level doubles the scale.
         */
        const val MY_POSITION_ZOOM: Double = 12.3

        /**
         * Degrees of longitude a phone sees at zoom 0, across the narrower side of the map: about 300 dp of a world
         * 512 dp wide. Each zoom level halves it.
         */
        private const val SIGHT_DEG = 210.0

        /** The whole world, as far out as the map goes. */
        private const val WHOLE_WORLD_ZOOM = 0.0

        /** Room around the outermost spots, and for the panel over the bottom of the map. */
        private const val MARGIN_ZOOM = 0.75

        /** Spots closer than this still get a region, not a street. */
        private const val MIN_SPAN_DEG = 0.01
        private const val HALF_TURN_DEG = 180.0

        /** The zoom of a camera at [current] that goes to the rider: in to [MY_POSITION_ZOOM], never further out than it was. */
        fun atRider(current: Double): Double = maxOf(current, MY_POSITION_ZOOM)

        /**
         * Where to look so that all of [points] are in sight: the map fits them exactly once it knows its size
         * ([fit]), and opens at a first guess for a phone so that move stays small: their middle, about as close as
         * fits them, from the whole world to a [REGION_ZOOM] region around a single spot. Spots on both sides of the
         * date line make a view of the whole world centred between them, which may show neither side.
         */
        fun showing(points: List<GeoPoint>): MapCameraUi {
            if (points.isEmpty()) return WORLD
            val south = points.minOf { it.latitude }
            val north = points.maxOf { it.latitude }
            val west = points.minOf { it.longitude }
            val east = points.maxOf { it.longitude }
            val middle = GeoPoint((south + north) / 2, (west + east) / 2)
            // Mercator stretches latitude by 1 / cos(latitude), so a span far north takes more of the screen.
            val stretch = 1 / cos(middle.latitude * PI / HALF_TURN_DEG)
            val span = maxOf(east - west, (north - south) * stretch, MIN_SPAN_DEG)
            val zoom = log2(SIGHT_DEG / span) - MARGIN_ZOOM
            return MapCameraUi(middle, zoom.coerceIn(WHOLE_WORLD_ZOOM, REGION_ZOOM), fit = points)
        }
    }
}
