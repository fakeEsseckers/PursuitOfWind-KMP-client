package id.esseckers.pursuitofwind.core.map

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import id.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme
import id.esseckers.pursuitofwind.core.domain.mapper.GeoMapper
import id.esseckers.pursuitofwind.core.resources.Res
import id.esseckers.pursuitofwind.core.resources.spot_map_water_label
import id.esseckers.pursuitofwind.data.model.GeoPoint
import id.esseckers.pursuitofwind.engine.model.SpotId
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.compose.resources.stringResource
import org.maplibre.compose.camera.CameraPosition
import org.maplibre.compose.expressions.dsl.asString
import org.maplibre.compose.expressions.dsl.const
import org.maplibre.compose.expressions.dsl.feature
import org.maplibre.compose.expressions.dsl.format
import org.maplibre.compose.expressions.dsl.span
import org.maplibre.compose.expressions.dsl.textOffset
import org.maplibre.compose.interaction.ClickResult
import org.maplibre.compose.interaction.MapInteractions
import org.maplibre.compose.layers.CircleLayer
import org.maplibre.compose.layers.FeaturesClickHandler
import org.maplibre.compose.layers.LocationIndicatorLayer
import org.maplibre.compose.layers.SymbolLayer
import org.maplibre.compose.location.LocationState
import org.maplibre.compose.location.rememberLocationState
import org.maplibre.compose.map.MapState
import org.maplibre.compose.map.MapUiOptions
import org.maplibre.compose.map.MaplibreMap
import org.maplibre.compose.map.StyleLoadState
import org.maplibre.compose.map.rememberMapState
import org.maplibre.compose.overlay.MapOverlay
import org.maplibre.compose.overlay.MapOverlayScope
import org.maplibre.compose.overlay.include
import org.maplibre.compose.sources.GeoJsonData
import org.maplibre.compose.sources.rememberGeoJsonSource
import org.maplibre.compose.style.BaseStyle
import org.maplibre.compose.util.MaplibreComposable
import org.maplibre.spatialk.geojson.Feature
import org.maplibre.spatialk.geojson.FeatureCollection
import org.maplibre.spatialk.geojson.Point
import org.maplibre.spatialk.geojson.Position

/**
 * [SpotMap] drawn by MapLibre with OpenFreeMap's vector tiles (OpenStreetMap data, free and without a key). MapLibre
 * shows the attribution, except on a thumbnail ([SpotMapUi.credits]). Bound on Android and iOS. The JVM runs tests only,
 * and there MapLibre needs Java 25 and a GPU, so tests bind a map of their own. [previewOptions] are the options a
 * preview draws with (no gestures or buttons come from them); Android passes the texture render mode, which only it has.
 */
internal class MapLibreSpotMap(
    private val previewOptions: MapUiOptions = MapUiOptions.None,
) : SpotMap {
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
        val currentMap by rememberUpdatedState(map)
        val currentOnSpot by rememberUpdatedState(onSpot)
        val reportBaseMap by rememberUpdatedState(onBaseMap)
        val colors = MapColors.current()
        val interactions = if (map.preview) MapInteractions.None else rememberInteractions(onTap)
        // Another attempt, or another base map, starts the map over.
        key(map.attempt, map.dark) {
            // The device's own position, read only once the system has let the app (the screen decides: `position.shown`).
            val location = rememberLocationState(enabled = map.position.shown)
            val state =
                rememberMapState(
                    baseStyle = BaseStyle.Uri(if (map.dark) DARK_STYLE_URL else STYLE_URL),
                    initialCameraPosition = CameraPosition(center = map.start.center.toPosition(), zoom = map.start.zoom),
                ) {
                    SpotLayers(currentMap, colors, currentOnSpot, location)
                }
            FitOnce(state, map.start.fit)
            if (!map.preview) {
                ZoomOnSteps(state, zoom)
                FollowCamera(state, camera)
            }
            CenterOnRider(state, location, centering = map.position.centering, byRider = map.position.byRider, onCentered = onCentered)
            val loadState = state.style.loadState
            LaunchedEffect(loadState) {
                when (loadState) {
                    StyleLoadState.Ready -> reportBaseMap(true)
                    is StyleLoadState.Failed -> reportBaseMap(false)
                    else -> Unit
                }
            }
            // The credits OpenStreetMap's licence asks for, and MapLibre's scale bar and compass, stay above what the screen
            // draws over; a picture has the credits alone, or nothing when it is a thumbnail. The zoom buttons are the
            // app's own ([MapControls]), so the library's are not included.
            MaplibreMap(
                modifier = modifier,
                state = state,
                viewportInsets = covered,
                interactions = interactions,
                uiOptions = if (map.preview) previewOptions else MapUiOptions.Standard,
                overlay = {
                    // Under the credits, the pin and the shore, which stay readable.
                    currentMap.wind?.let { WindStreams(it, onDark = map.dark, modifier = Modifier.matchParentSize()) }
                    include(map.ornaments())
                    // The layers of the map lie under everything drawn here, so the pin of a picture is drawn here too.
                    currentMap.pin?.takeIf { map.preview }?.let { PinDot(colors.pin, colors.outline, Modifier.placedAt(it.toPosition())) }
                    Shore(currentMap, state, colors)
                },
            )
        }
    }

    /** What the library draws over the map: everything on a map to move, only the credits on a picture, or not even them. */
    private fun SpotMapUi.ornaments(): MapOverlay =
        when {
            !preview -> MapOverlay.Default
            credits -> MapOverlay.AttributionOnly
            else -> MapOverlay.None
        }

    private companion object {
        /** OpenFreeMap's general-purpose style: roads, water and place names. */
        const val STYLE_URL = "https://tiles.openfreemap.org/styles/liberty"

        /** Its dark style, for the small pictures in dark cards. */
        const val DARK_STYLE_URL = "https://tiles.openfreemap.org/styles/dark"
    }
}

/** Taps on the map; a tap on a marker is the marker's, unless the marker lets it through. */
@Composable
private fun rememberInteractions(onTap: (GeoPoint) -> Unit): MapInteractions {
    val tap by rememberUpdatedState(onTap)
    return remember {
        MapInteractions {
            callbacks {
                // After the markers: a tap on one is theirs, a tap anywhere else is the map's.
                click {
                    onUnhandled { event ->
                        event.position?.let { tap(it.toGeoPoint()) }
                        ClickResult.Consume
                    }
                }
            }
        }
    }
}

/** The shore of the spot being placed, around its pin, once the rider showed where its water is. */
@Composable
private fun MapOverlayScope.Shore(
    map: SpotMapUi,
    state: MapState,
    colors: MapColors,
) {
    val pin = map.pin
    val water = map.water
    val sectors = map.sectors
    if (pin != null && water != null && sectors != null) {
        ShoreCompass(
            water = water,
            sectors = sectors,
            // The rendered camera follows a rotation as it happens; the camera position only once it stops.
            mapBearing = state.viewport?.cameraPosition?.bearing ?: state.cameraPosition.bearing,
            waterLabel = stringResource(Res.string.spot_map_water_label),
            rideable = colors.rideable,
            danger = colors.danger,
            arrow = colors.pin,
            modifier = Modifier.placedAt(pin.toPosition()),
        )
    }
}

/**
 * The colors the map draws with, from the app's theme. A base map with names on it is light in both themes, so they are
 * dark with a light halo, as on any street map; the dark one is only for a picture of one place.
 */
private data class MapColors(
    val rideable: Color,
    val danger: Color,
    val pin: Color,
    val spot: Color,
    val outline: Color,
    val name: Color,
) {
    companion object {
        @Composable
        fun current(): MapColors {
            val verdicts = PursuitOfWindTheme.colors
            val scheme = MaterialTheme.colorScheme
            return MapColors(
                rideable = verdicts.go.accent,
                danger = verdicts.noGo.accent,
                pin = scheme.tertiary,
                spot = scheme.primary,
                outline = Color.White,
                name = Color.Black,
            )
        }
    }
}

/**
 * The pin of the spot being placed under the markers, so a marker on top of the pin stays tappable, and the
 * rider's position ([location]) when the screen shows it. A picture has its pin in the overlay ([PinDot]).
 */
@Composable
@MaplibreComposable
private fun SpotLayers(
    map: SpotMapUi,
    colors: MapColors,
    onSpot: (SpotId) -> Unit,
    location: LocationState,
) {
    val pin = map.pin
    if (pin != null && !map.preview) {
        val point = rememberGeoJsonSource(points(listOf(pin to JsonObject(emptyMap()))))
        CircleLayer(
            id = "spot-pin",
            source = point,
            color = const(colors.pin),
            radius = const(PIN_RADIUS),
            strokeColor = const(colors.outline),
            strokeWidth = const(PIN_OUTLINE),
        )
    }
    // The rider's own position, under the spots so that a spot next to it stays tappable.
    if (map.position.shown) LocationIndicatorLayer(id = "my-position", locationState = location)
    // While a spot is being placed, a tap on a marker is a tap on the map there.
    Markers(map.markers, colors, onSpot = if (map.pickable) onSpot else null)
}

/**
 * The rider's spots, each with its name under it; the selected one stands out. A tap on one goes to [onSpot]; with none,
 * it goes on to the map.
 */
@Composable
@MaplibreComposable
private fun Markers(
    markers: List<SpotMarkerUi>,
    colors: MapColors,
    onSpot: ((SpotId) -> Unit)?,
) {
    val source = rememberGeoJsonSource(markers.markerPoints())
    val selected = rememberGeoJsonSource(markers.filter { it.selected }.markerPoints())
    val tapped = markerTaps(onSpot)
    CircleLayer(
        id = "spots",
        source = source,
        color = const(colors.spot),
        radius = const(8.dp),
        strokeColor = const(colors.outline),
        strokeWidth = const(2.dp),
        onClick = tapped,
        hitPadding = MARKER_HIT_PADDING,
    )
    CircleLayer(
        id = "spot-selected",
        source = selected,
        color = const(colors.pin),
        radius = const(10.dp),
        strokeColor = const(colors.outline),
        strokeWidth = const(3.dp),
        onClick = tapped,
        hitPadding = MARKER_HIT_PADDING,
    )
    SymbolLayer(
        id = "spot-names",
        source = source,
        textField = format(span(feature[NAME].asString())),
        textFont = const(listOf(FONT)),
        textSize = const(0.9.em),
        textOffset = textOffset(0.em, 1.4.em),
        textColor = const(colors.name),
        textHaloColor = const(colors.outline),
        textHaloWidth = const(1.5.dp),
    )
}

/** A tap on a marker goes to [onSpot]; with none, it goes on to the map. */
private fun markerTaps(onSpot: ((SpotId) -> Unit)?): FeaturesClickHandler =
    { features ->
        val spotId =
            features.firstNotNullOfOrNull {
                it.properties
                    ?.get(ID)
                    ?.jsonPrimitive
                    ?.content
            }
        if (onSpot == null || spotId == null) {
            ClickResult.Pass
        } else {
            onSpot(SpotId(spotId))
            ClickResult.Consume
        }
    }

private fun List<SpotMarkerUi>.markerPoints(): GeoJsonData = points(map { it.location to it.properties() })

private fun SpotMarkerUi.properties(): JsonObject = JsonObject(mapOf(ID to JsonPrimitive(id.value), NAME to JsonPrimitive(name)))

private fun points(points: List<Pair<GeoPoint, JsonObject>>): GeoJsonData =
    GeoJsonData.Features(FeatureCollection(points.map { (point, properties) -> Feature(Point(point.toPosition()), properties) }))

internal fun GeoPoint.toPosition(): Position = Position(longitude = longitude, latitude = latitude)

/** A place on another copy of the world, past the date line, is on this one. */
internal fun Position.toGeoPoint(): GeoPoint = GeoPoint(latitude = latitude, longitude = GeoMapper.normalizeLongitude(longitude))

private const val ID = "id"
private const val NAME = "name"

/** A font OpenFreeMap serves glyphs for; MapLibre's default fonts are not among them. */
private const val FONT = "Noto Sans Regular"

/** Around an 8 dp marker, a touch target of 48 dp. */
private val MARKER_HIT_PADDING = 16.dp
