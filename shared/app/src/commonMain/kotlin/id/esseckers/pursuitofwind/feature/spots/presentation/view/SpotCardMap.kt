package id.esseckers.pursuitofwind.feature.spots.presentation.view

import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import id.esseckers.pursuitofwind.core.designsystem.icon.AppIcons
import id.esseckers.pursuitofwind.core.designsystem.theme.Sizes
import id.esseckers.pursuitofwind.core.designsystem.theme.Spacing
import id.esseckers.pursuitofwind.core.map.CenterPin
import id.esseckers.pursuitofwind.core.map.MapCameraUi
import id.esseckers.pursuitofwind.core.map.MapPreview
import id.esseckers.pursuitofwind.core.map.SpotMap
import id.esseckers.pursuitofwind.core.map.SpotMapUi
import id.esseckers.pursuitofwind.core.resources.Res
import id.esseckers.pursuitofwind.core.resources.my_spots_forecast_switch
import id.esseckers.pursuitofwind.core.resources.my_spots_in_forecast
import id.esseckers.pursuitofwind.core.resources.my_spots_map
import id.esseckers.pursuitofwind.core.resources.my_spots_to_forecast
import id.esseckers.pursuitofwind.core.resources.open_spot
import id.esseckers.pursuitofwind.feature.spots.presentation.model.MySpotUi
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsIntent
import org.jetbrains.compose.resources.stringResource

/**
 * Where the spot is, at the top of its card: a small map with a pin in its middle and the wind there now over it. A tap
 * on it opens the spot's forecast. The switch on it takes the spot into the daily forecast or out of it. The map stands
 * still, in dark colors in the dark theme, and too small to name its sources: the map of the spot's screen does. Without
 * a connection a quiet strip with the pin takes its place.
 */
@Composable
internal fun SpotCardMap(
    spot: MySpotUi,
    map: SpotMap,
    onIntent: (SpotsIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    // The map opens at its place and stays there, so a moved spot gets a new one.
    key(spot.location) {
        var baseMapFailed by remember { mutableStateOf(false) }
        val fontScale = LocalDensity.current.fontScale
        MapPreview(
            preview =
                SpotMapUi(
                    start = MapCameraUi(spot.location, MapCameraUi.SPOT_ZOOM),
                    preview = true,
                    dark = MaterialTheme.colorScheme.background.luminance() < DARK_LUMINANCE,
                    credits = false,
                    wind = spot.wind,
                ),
            map = map,
            baseMapFailed = baseMapFailed,
            height = if (fontScale > ONE_LINE_MAX_FONT_SCALE) MAP_HEIGHT * fontScale else MAP_HEIGHT,
            description = stringResource(Res.string.my_spots_map, spot.name),
            openLabel = stringResource(Res.string.open_spot, spot.name),
            tag = "myspots.map.${spot.id.value}",
            onBaseMap = { baseMapFailed = !it },
            onOpen = { onIntent(SpotsIntent.OpenSpot(spot.id)) }.takeUnless { spot.restoring },
            modifier = modifier,
            shape = RectangleShape,
            offline = null,
        ) {
            CenterPin(covered = PaddingValues())
            if (!spot.restoring) {
                Box(modifier = Modifier.matchParentSize().padding(horizontal = Spacing.s)) {
                    ForecastSwitch(spot, onIntent, modifier = Modifier.align(Alignment.TopStart))
                }
            }
        }
    }
}

/** "In forecast" with a check mark while Today counts the spot, "To forecast" with a plus while it does not. */
@Composable
private fun ForecastSwitch(
    spot: MySpotUi,
    onIntent: (SpotsIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(Res.string.my_spots_forecast_switch, spot.name)
    val toggle = { onIntent(SpotsIntent.SetInForecast(spot.id, inForecast = !spot.inForecast)) }
    FilterChip(
        selected = spot.inForecast,
        onClick = toggle,
        label = { Text(stringResource(if (spot.inForecast) Res.string.my_spots_in_forecast else Res.string.my_spots_to_forecast)) },
        leadingIcon = { ChipIcon(if (spot.inForecast) AppIcons.Check else AppIcons.Plus) },
        shape = CircleShape,
        colors = FilterChipDefaults.filterChipColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier =
            modifier
                // The chip is lower than the room it takes, and the map is right behind it: a tap just beside the chip is for it.
                .pointerInput(toggle) { detectTapGestures { toggle() } }
                .semantics { contentDescription = description }
                .testTag("myspots.forecast.${spot.id.value}"),
    )
}

@Composable
private fun ChipIcon(icon: ImageVector) {
    Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(Sizes.iconSmall))
}

/** Enough for the pin beside the switch; it grows with a large font, whose wider switch then stands above the pin. */
private val MAP_HEIGHT = 112.dp

/** A background darker than this belongs to the dark theme. */
private const val DARK_LUMINANCE = 0.5f
