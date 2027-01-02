package id.esseckers.pursuitofwind.core.map

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpRect
import androidx.compose.ui.unit.dp
import id.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme
import id.esseckers.pursuitofwind.data.model.GeoPoint
import id.esseckers.pursuitofwind.data.model.WindUnit
import id.esseckers.pursuitofwind.engine.DecisionEngine
import id.esseckers.pursuitofwind.engine.model.Bearing
import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.engine.model.WindSpeed
import kotlin.test.Test
import kotlin.test.assertTrue

@OptIn(ExperimentalTestApi::class)
class MapPreviewTest {
    /** The shore of a spot where the real map puts it: in the middle of what is not covered. */
    private object ShoreOnly : SpotMap {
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
            Box(modifier = modifier.padding(covered), contentAlignment = Alignment.Center) {
                ShoreCompass(
                    water = checkNotNull(map.water),
                    sectors = checkNotNull(map.sectors),
                    mapBearing = 0.0,
                    waterLabel = WATER,
                    rideable = Color.Green,
                    danger = Color.Red,
                    arrow = Color.Black,
                    modifier = Modifier.testTag(SHORE),
                )
            }
        }
    }

    private fun picture(water: Bearing) =
        SpotMapUi(
            pin = GeoPoint(latitude = 54.0, longitude = 8.0),
            water = water,
            sectors = DecisionEngine.sectorsFacing(water),
            preview = true,
            // The longest words a label can have.
            wind = MapWindUi(Bearing(225.0), WindSpeed.knots(25.0), WindUnit.METERS_PER_SECOND, time = "16:00"),
        )

    @Test
    fun `the wind's words stand clear of the water's label and the shore keeps inside the picture`() {
        for (fontScale in listOf(1f, 1.3f, 2f)) {
            runComposeUiTest {
                var water by mutableStateOf(Bearing(0.0))
                setContent {
                    CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                        PursuitOfWindTheme {
                            MapPreview(
                                preview = picture(water),
                                map = ShoreOnly,
                                baseMapFailed = false,
                                height = HEIGHT,
                                description = "",
                                openLabel = "",
                                tag = "map",
                                onBaseMap = {},
                                onOpen = null,
                                modifier = Modifier.width(WIDTH),
                            )
                        }
                    }
                }
                for (degrees in 0 until 360 step 15) {
                    water = Bearing(degrees.toDouble())
                    waitForIdle()
                    val words = onNodeWithTag("map.wind").getUnclippedBoundsInRoot()
                    val label = onNodeWithText(WATER).getUnclippedBoundsInRoot()
                    val shore = onNodeWithTag(SHORE).getUnclippedBoundsInRoot()
                    val ringBottom = (shore.top + shore.bottom) / 2 + RING_RADIUS

                    assertTrue(!words.touches(label), "Water at $degrees°, font $fontScale: $words covers $label")
                    assertTrue(ringBottom <= HEIGHT, "Water at $degrees°, font $fontScale: the ring ends at $ringBottom")
                }
            }
        }
    }

    private fun DpRect.touches(other: DpRect): Boolean =
        left < other.right && other.left < right && top < other.bottom && other.top < bottom

    private companion object {
        const val WATER = "water"
        const val SHORE = "shore"

        /** The map of a spot's screen on a phone 360 dp wide. */
        val WIDTH = 328.dp
        val HEIGHT = 224.dp
        val RING_RADIUS = 58.dp
    }
}
