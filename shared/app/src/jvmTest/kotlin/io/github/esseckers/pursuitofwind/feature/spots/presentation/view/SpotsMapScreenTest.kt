package io.github.esseckers.pursuitofwind.feature.spots.presentation.view

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import io.github.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme
import io.github.esseckers.pursuitofwind.core.location.MyLocationIntent
import io.github.esseckers.pursuitofwind.core.map.CatalogView
import io.github.esseckers.pursuitofwind.core.map.MyPositionUi
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsIntent
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState
import io.github.esseckers.pursuitofwind.feature.spots.presentation.preview.SpotsPreviewData
import io.github.esseckers.pursuitofwind.testing.PHONE_DENSITY
import io.github.esseckers.pursuitofwind.testing.PHONE_SIZE
import io.github.esseckers.pursuitofwind.testing.ScriptedSpotMap
import io.github.esseckers.pursuitofwind.testing.assertColumnOn
import io.github.esseckers.pursuitofwind.testing.assertZoomButtonsAskTheMap
import io.github.esseckers.pursuitofwind.testing.checkTexts
import io.github.esseckers.pursuitofwind.testing.mapControls
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
    fun `no switch while loading or when there is an error`() =
        runComposeUiTest {
            show(SpotsPreviewData.loading)
            onNodeWithTag("myspots.view.MAP").assertDoesNotExist()
            onNodeWithTag("map").assertDoesNotExist()

            show(SpotsPreviewData.error)
            onNodeWithTag("myspots.view.MAP").assertDoesNotExist()
            onNodeWithTag("map").assertDoesNotExist()
        }

    @Test
    fun `with no followed spot the catalog is on the map, a tap opens a spot and add spots floats over it`() =
        runComposeUiTest {
            show(SpotsPreviewData.emptyOnMap)

            onNodeWithTag("myspots.view.MAP").assert(isSelected())
            onNodeWithTag("map").assertExists()
            onNodeWithTag("myspots.empty").assertDoesNotExist()
            assertEquals(4, map.shown!!.markers.size)
            assertTrue(map.shown!!.markers.none { it.followed })
            runOnIdle { map.tapSpot(SpotsPreviewData.dunePoint.id) }
            onNodeWithTag("myspots.add").performClick()

            assertEquals(listOf(SpotsIntent.OpenSpot(SpotsPreviewData.dunePoint.id), SpotsIntent.AddSpots), intents)
        }

    @Test
    fun `with no followed spot the switch leads to the empty list and back to the map`() =
        runComposeUiTest {
            show(SpotsPreviewData.emptyOnMap)
            onNodeWithTag("myspots.view.LIST").performClick()
            assertEquals(listOf<SpotsIntent>(SpotsIntent.Show(CatalogView.LIST)), intents)

            show(SpotsPreviewData.empty)
            onNodeWithTag("myspots.view.LIST").assert(isSelected())
            onNodeWithTag("myspots.empty").assertExists()
            onNodeWithTag("map").assertDoesNotExist()
            onNodeWithTag("myspots.add").assertDoesNotExist()
            onNodeWithTag("myspots.view.MAP").performClick()
            assertEquals(SpotsIntent.Show(CatalogView.MAP), intents.last())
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

    @Test
    fun `the map has the apps own zoom buttons and my location under them in one column`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(SpotsPreviewData.onMap)

            val controls = mapControls("myspots")
            onNodeWithTag("myspots.zoomIn").assert(hasContentDescription("Zoom in"))
            onNodeWithTag("myspots.zoomOut").assert(hasContentDescription("Zoom out"))
            onNodeWithTag("myspots.myLocation").assert(hasContentDescription("My location"))
            val shown = onNodeWithTag("map").fetchSemanticsNode().boundsInRoot
            val covered = checkNotNull(map.covered).calculateBottomPadding().value * PHONE_DENSITY.density
            controls.assertColumnOn(shown, covered, PHONE_DENSITY.density)
        }

    @Test
    fun `zoom in and zoom out ask the map for one level each and my location is still the riders call`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(SpotsPreviewData.onMap)

            assertZoomButtonsAskTheMap("myspots", map)
            assertEquals(emptyList(), intents)
            onNodeWithTag("myspots.myLocation").performClick()

            assertEquals(listOf<SpotsIntent>(SpotsIntent.Location(MyLocationIntent.Tap)), intents)
        }

    @Test
    fun `russian speakers get the zoom buttons in russian`() =
        runComposeUiTest {
            Locale.setDefault(Locale.forLanguageTag("ru"))
            show(SpotsPreviewData.onMap)

            onNodeWithTag("myspots.zoomIn").assert(hasContentDescription("Приблизить"))
            onNodeWithTag("myspots.zoomOut").assert(hasContentDescription("Отдалить"))
        }

    @Test
    fun `the map draws the position and goes to the rider only while the state says so`() =
        runComposeUiTest {
            show(SpotsPreviewData.onMap)
            assertEquals(MyPositionUi(shown = false, centering = false), map.shown?.position)

            show(SpotsPreviewData.locating)
            assertEquals(MyPositionUi(shown = true, centering = true, byRider = true), map.shown?.position)
        }

    @Test
    fun `the map tells the screen whether the camera went to the rider`() =
        runComposeUiTest {
            show(SpotsPreviewData.locating)

            runOnIdle {
                map.centered(found = true)
                map.centered(found = false)
            }

            assertEquals(
                listOf<SpotsIntent>(
                    SpotsIntent.Location(MyLocationIntent.Centered(found = true)),
                    SpotsIntent.Location(MyLocationIntent.Centered(found = false)),
                ),
                intents,
            )
        }

    @Test
    fun `a position that is off for the app says so and the settings button opens the settings`() =
        runComposeUiTest {
            show(SpotsPreviewData.locationOff)

            onNodeWithTag("myspots.myLocation.notice")
                .assert(hasText("Location access is turned off for this app in the phone’s settings."))
            onNodeWithTag("myspots.myLocation.dismiss").assertDoesNotExist()
            onNodeWithTag("myspots.myLocation.settings").assert(hasText("Open settings")).performClick()

            assertEquals(listOf<SpotsIntent>(SpotsIntent.Location(MyLocationIntent.OpenSettings)), intents)
        }

    @Test
    fun `no position says so and the notice can be closed`() =
        runComposeUiTest {
            show(SpotsPreviewData.noPosition)

            onNodeWithTag("myspots.myLocation.notice")
                .assert(hasText("Your position is not available. Check that location is turned on on the phone."))
            onNodeWithTag("myspots.myLocation.settings").assertDoesNotExist()
            onNodeWithTag("myspots.myLocation.dismiss").assert(hasText("Close")).performClick()

            assertEquals(listOf<SpotsIntent>(SpotsIntent.Location(MyLocationIntent.DismissNotice)), intents)
        }

    @Test
    fun `without a notice about the position the map shows none`() =
        runComposeUiTest {
            show(SpotsPreviewData.onMap)

            onNodeWithTag("myspots.myLocation.notice").assertDoesNotExist()
        }

    @Test
    fun `russian speakers get the button and the notice in russian`() =
        runComposeUiTest {
            Locale.setDefault(Locale.forLanguageTag("ru"))
            show(SpotsPreviewData.locationOff)

            onNodeWithTag("myspots.myLocation").assert(hasContentDescription("Моё местоположение"))
            onNodeWithTag("myspots.myLocation.notice")
                .assert(hasText("Доступ к местоположению выключен для приложения в настройках телефона."))
            onNodeWithTag("myspots.myLocation.settings").assert(hasText("Открыть настройки"))
        }

    @Test
    fun `the controls keep clear of the notices and the floating buttons and no text is cut off at twice the font size`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(SpotsPreviewData.locationOff, fontScale = 2f)

            val controls = mapControls("myspots")
            onNodeWithTag("myspots.myLocation.settings").assertIsDisplayed()
            for (tag in listOf("myspots.myLocation.notice", "myspots.add")) {
                val other = onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
                assertFalse(controls.column.overlaps(other), "controls ${controls.column} overlap $tag $other")
            }
            val shown = onNodeWithTag("map").fetchSemanticsNode().boundsInRoot
            val covered = checkNotNull(map.covered).calculateBottomPadding().value * PHONE_DENSITY.density
            controls.assertColumnOn(shown, covered, PHONE_DENSITY.density)
            assertEquals(emptySet(), checkTexts().cutOff)
        }
}
