package io.github.esseckers.pursuitofwind.feature.spots.presentation.view

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import io.github.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme
import io.github.esseckers.pursuitofwind.core.map.CatalogView
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsIntent
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState
import io.github.esseckers.pursuitofwind.feature.spots.presentation.preview.SpotsPreviewData
import io.github.esseckers.pursuitofwind.testing.PHONE_DENSITY
import io.github.esseckers.pursuitofwind.testing.PHONE_SIZE
import io.github.esseckers.pursuitofwind.testing.ScriptedSpotMap
import io.github.esseckers.pursuitofwind.testing.checkTexts
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The Spots tab's map on the desktop runtime, with a scripted map: what it shows and what it sends. */
@OptIn(ExperimentalTestApi::class)
class SpotsMapScreenTest {
    private val intents = mutableListOf<SpotsIntent>()
    private val map = ScriptedSpotMap()
    private val systemLocale = Locale.getDefault()

    @BeforeTest
    fun english() {
        Locale.setDefault(Locale.ENGLISH)
    }

    @AfterTest
    fun restoreLocale() {
        Locale.setDefault(systemLocale)
    }

    private fun ComposeUiTest.show(
        state: SpotsState,
        fontScale: Float = 1f,
    ) {
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                PursuitOfWindTheme(darkTheme = false) { SpotsScreen(state = state, map = map, onIntent = { intents += it }) }
            }
        }
    }

    @Test
    fun `the tab opens on the map with the switch showing the map first`() =
        runComposeUiTest {
            show(SpotsPreviewData.onMap)

            onNodeWithTag("myspots.view.MAP").assert(hasText("Map")).assert(isSelected())
            onNodeWithTag("myspots.view.LIST").assert(hasText("List"))
            onNodeWithTag("map").assertExists()
            onNodeWithTag("myspots.list").assertDoesNotExist()
            assertEquals(SpotsPreviewData.onMap.map, map.shown)
        }

    @Test
    fun `the map draws the whole catalog with the followed spots marked`() =
        runComposeUiTest {
            show(SpotsPreviewData.onMap)

            val markers = map.shown!!.markers
            assertEquals(listOf("Dune Point", "Lake Weiss", "Nordstrand Bay", "Salt Lagoon"), markers.map { it.name }.sorted())
            assertEquals(listOf("Lake Weiss", "Nordstrand Bay", "Salt Lagoon"), markers.filter { it.followed }.map { it.name }.sorted())
            assertEquals(listOf("Dune Point"), markers.filter { !it.followed }.map { it.name })
        }

    @Test
    fun `a tap on any spot opens its screen and a tap beside the spots does nothing`() =
        runComposeUiTest {
            show(SpotsPreviewData.onMap)

            runOnIdle {
                map.tapSpot(SpotsPreviewData.dunePoint.id)
                map.tapSpot(SpotsPreviewData.nordstrand.spot.id)
                map.tap(GeoPoint(54.0, 9.0))
                map.longPress(GeoPoint(54.0, 9.0))
            }

            assertEquals(
                listOf<SpotsIntent>(
                    SpotsIntent.OpenSpot(SpotsPreviewData.dunePoint.id),
                    SpotsIntent.OpenSpot(SpotsPreviewData.nordstrand.spot.id),
                ),
                intents,
            )
        }

    @Test
    fun `the switch sends the view and the list is the screen as it was`() =
        runComposeUiTest {
            show(SpotsPreviewData.onMap)
            onNodeWithTag("myspots.view.LIST").performClick()

            assertEquals(listOf<SpotsIntent>(SpotsIntent.Show(CatalogView.LIST)), intents)

            show(SpotsPreviewData.ready)
            onNodeWithTag("myspots.list").assertExists()
            onNodeWithTag("map").assertDoesNotExist()
            onNodeWithTag("myspots.view.LIST").assert(isSelected())
        }

    @Test
    fun `without a base map the list shows by itself and the rider can still switch`() =
        runComposeUiTest {
            show(SpotsPreviewData.mapOffline)

            onNodeWithTag("myspots.list").assertExists()
            onNodeWithTag("map").assertDoesNotExist()
            onNodeWithTag("myspots.view.LIST").assert(isSelected())
            onNodeWithTag("myspots.view.MAP").performClick()

            assertEquals(listOf<SpotsIntent>(SpotsIntent.Show(CatalogView.MAP)), intents)
        }

    @Test
    fun `a map that did not load says so and loads again`() =
        runComposeUiTest {
            show(SpotsPreviewData.mapChosenOffline)

            onNodeWithTag("map").assertExists()
            onNodeWithTag("myspots.basemap.notice").assert(hasText("The map did not load. Check your connection."))
            onNodeWithTag("myspots.basemap.retry").performClick()
            runOnIdle { map.baseMap(loaded = false) }

            assertEquals(listOf(SpotsIntent.RetryBaseMap, SpotsIntent.BaseMap(loaded = false)), intents)
        }

    @Test
    fun `screen readers hear the map and open its spots from it`() =
        runComposeUiTest {
            show(SpotsPreviewData.onMap)

            val actions =
                onNodeWithTag("map")
                    .assert(hasContentDescription("Map of spots"))
                    .fetchSemanticsNode()
                    .config[SemanticsActions.CustomActions]
            assertEquals(
                listOf("Open Dune Point", "Open Lake Weiss", "Open Nordstrand Bay", "Open Salt Lagoon"),
                actions.map { it.label }.sorted(),
            )
            runOnIdle { actions.first { it.label == "Open Dune Point" }.action() }

            assertEquals(listOf<SpotsIntent>(SpotsIntent.OpenSpot(SpotsPreviewData.dunePoint.id)), intents)
        }

    @Test
    fun `the map has a refresh button like the list and says when the data may not be current`() =
        runComposeUiTest {
            show(SpotsPreviewData.mapStale)

            onNodeWithTag("map").assertExists()
            onNodeWithTag("myspots.notice").assert(hasText("No connection. Showing the saved list of spots."))
            onNodeWithTag("myspots.retry").performClick()
            onNodeWithTag("myspots.refresh").assert(hasContentDescription("Refresh")).performClick()

            assertEquals(listOf<SpotsIntent>(SpotsIntent.Refresh, SpotsIntent.Refresh), intents)
        }

    @Test
    fun `a catalog that could not be fetched does not put a notice over the list`() =
        runComposeUiTest {
            show(
                SpotsPreviewData.mapStale.copy(view = CatalogView.LIST),
            )

            onNodeWithTag("myspots.list").assertExists()
            onNodeWithTag("myspots.notice").assertDoesNotExist()
            onNodeWithTag("myspots.refresh").performClick()

            assertEquals(listOf<SpotsIntent>(SpotsIntent.Refresh), intents)
        }

    @Test
    fun `no switch while loading or with no followed spot`() =
        runComposeUiTest {
            show(SpotsPreviewData.empty)

            onNodeWithTag("myspots.view").assertDoesNotExist()
            onNodeWithTag("map").assertDoesNotExist()
        }

    @Test
    fun `russian speakers get the switch in russian with the map first`() =
        runComposeUiTest {
            Locale.setDefault(Locale.forLanguageTag("ru"))
            show(SpotsPreviewData.onMap)

            onNodeWithTag("myspots.view.MAP").assert(hasText("Карта"))
            onNodeWithTag("myspots.view.LIST").assert(hasText("Список"))
        }

    @Test
    fun `the map and its notice leave room for add spots and no text is cut off at twice the font size`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(SpotsPreviewData.mapChosenOffline, fontScale = 2f)

            val notice = onNodeWithTag("myspots.basemap.notice").fetchSemanticsNode().boundsInRoot
            val add = onNodeWithTag("myspots.add").fetchSemanticsNode().boundsInRoot
            val fit = checkTexts()

            assertTrue(notice.bottom <= add.top || notice.right <= add.left, "The notice $notice is under the add button $add")
            assertEquals(emptySet(), fit.cutOff)
        }
}
