package io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.view

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import io.github.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Sizes
import io.github.esseckers.pursuitofwind.core.location.MyLocationIntent
import io.github.esseckers.pursuitofwind.core.map.CatalogView
import io.github.esseckers.pursuitofwind.core.map.MyPositionUi
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.model.SpotPickerIntent
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.model.SpotPickerState
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.preview.SpotPickerPreviewData
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.preview.SpotPickerPreviewData.dune
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.preview.SpotPickerPreviewData.lakeWeiss
import io.github.esseckers.pursuitofwind.feature.spotpicker.withAChoice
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

/** The spot picker's map on the desktop runtime, with a scripted map: what it shows and what it sends. */
@OptIn(ExperimentalTestApi::class)
class SpotPickerMapScreenTest {
    private val intents = mutableListOf<SpotPickerIntent>()
    private var maps = 0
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
        state: SpotPickerState,
        fontScale: Float = 1f,
    ) {
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                PursuitOfWindTheme(darkTheme = false) {
                    SpotPickerScreen(state = state, map = map, onIntent = { intents += it }, onBack = {}, onOpenMap = { maps++ })
                }
            }
        }
    }

    @Test
    fun `the switch shows the catalog as a list or on the map`() =
        runComposeUiTest {
            show(SpotPickerPreviewData.chosen)

            onNodeWithTag("spots.view.LIST").assert(hasText("List")).assert(isSelected())
            onNodeWithTag("spots.view.MAP").assert(hasText("Map")).performClick()
            onNodeWithTag("map").assertDoesNotExist()

            assertEquals(listOf<SpotPickerIntent>(SpotPickerIntent.Show(CatalogView.MAP)), intents)
        }

    @Test
    fun `the map gets the catalog and a spot picked on it shows under it to choose and copy`() =
        runComposeUiTest {
            show(SpotPickerPreviewData.onMap)

            assertEquals(SpotPickerPreviewData.onMap.map, map.shown)
            onNodeWithTag("spots.toggle.lake-weiss").assert(hasText("Lake Weiss")).performClick()
            onNodeWithTag("spots.coordinates.lake-weiss").assert(hasAnyDescendant(hasText("52.41230, 11.62740")))
            onNodeWithTag("spots.copy.lake-weiss").performClick()
            onNodeWithTag("spots.view.LIST").performClick()

            assertEquals(
                listOf(
                    SpotPickerIntent.Toggle(lakeWeiss.id),
                    SpotPickerIntent.CopyCoordinates(lakeWeiss.id),
                    SpotPickerIntent.Show(CatalogView.LIST),
                ),
                intents,
            )
        }

    @Test
    fun `taps on the spots pick them and a tap beside them puts the pick away`() =
        runComposeUiTest {
            show(SpotPickerPreviewData.onMap)

            runOnIdle {
                map.tapSpot(dune.id)
                map.tap(GeoPoint(54.0, 9.0))
                map.longPress(GeoPoint(54.0, 9.0))
            }

            assertEquals(listOf(SpotPickerIntent.PickOnMap(dune.id), SpotPickerIntent.TapMap), intents)
        }

    @Test
    fun `before a spot is picked the add button floats over the map`() =
        runComposeUiTest {
            show(SpotPickerPreviewData.mapOffline)

            onNodeWithTag("spots.mapAdd").assertDoesNotExist()
            onNodeWithTag("spots.map").assert(hasText("Create a new spot")).performClick()

            assertEquals(1, maps)
        }

    @Test
    fun `with no notice and no spot picked there is no panel, and the height of a panel that left does not linger`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            // One composition throughout: the panel's last height is what a stale guard would keep covering.
            var state by mutableStateOf(SpotPickerPreviewData.onMap)
            setContent {
                PursuitOfWindTheme(darkTheme = false) {
                    SpotPickerScreen(state = state, map = map, onIntent = { intents += it }, onBack = {}, onOpenMap = {})
                }
            }

            onNodeWithTag("spots.mapPanel").assertIsDisplayed()
            assertTrue(checkNotNull(map.covered).calculateBottomPadding() > Sizes.fabClearance)

            state = SpotPickerPreviewData.mapClear
            waitForIdle()

            onNodeWithTag("spots.mapPanel").assertDoesNotExist()
            // The map's room is the floating buttons' and the navigation bar's, never a padded or stale panel.
            val covered = checkNotNull(map.covered).calculateBottomPadding()
            assertEquals(Sizes.fabClearance, covered)
            // With the panel gone nothing reaches the controls: they are back at the middle of the whole map.
            val shown = onNodeWithTag("map").fetchSemanticsNode().boundsInRoot
            val controls = mapControls("spots")
            controls.assertColumnOn(shown, covered.value * PHONE_DENSITY.density, PHONE_DENSITY.density)
            assertEquals(shown.center.y, controls.column.center.y, 1f)
        }

    @Test
    fun `a map that did not load says so and loads again`() =
        runComposeUiTest {
            show(SpotPickerPreviewData.mapOffline)
            runOnIdle { map.baseMap(loaded = false) }

            onNodeWithTag("spots.basemap.notice").assert(hasText("The map did not load. Check your connection."))
            onNodeWithTag("spots.basemap.retry").performClick()

            assertEquals(listOf(SpotPickerIntent.BaseMap(loaded = false), SpotPickerIntent.RetryBaseMap), intents)
        }

    @Test
    fun `offline the map says the spots are the saved ones and refreshes them`() =
        runComposeUiTest {
            show(SpotPickerPreviewData.mapOffline)

            onNodeWithTag("spots.notice").assert(hasText("No connection. Showing the saved list of spots."))
            onNodeWithTag("spots.retry").performClick()

            assertEquals(listOf<SpotPickerIntent>(SpotPickerIntent.Refresh), intents)
        }

    @Test
    fun `screen readers hear the map and pick its spots from it`() =
        runComposeUiTest {
            show(SpotPickerPreviewData.onMap)

            val actions =
                onNodeWithTag("map")
                    .assert(hasContentDescription("Map of spots"))
                    .fetchSemanticsNode()
                    .config[SemanticsActions.CustomActions]
            assertEquals(
                listOf("Select Dune Point", "Select Lake Weiss", "Select Nordstrand Bay", "Select Salt Lagoon"),
                actions.map { it.label }.sorted(),
            )
            runOnIdle { actions.first { it.label == "Select Dune Point" }.action() }

            assertEquals(listOf<SpotPickerIntent>(SpotPickerIntent.PickOnMap(dune.id)), intents)
        }

    @Test
    fun `russian speakers get the switch in russian`() =
        runComposeUiTest {
            Locale.setDefault(Locale.forLanguageTag("ru"))
            show(SpotPickerPreviewData.mapOffline)

            onNodeWithTag("spots.view.LIST").assert(hasText("Список"))
            onNodeWithTag("spots.view.MAP").assert(hasText("Карта"))
        }

    @Test
    fun `the panel leaves room for the map and no text is cut off at twice the font size`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(SpotPickerPreviewData.onMap, fontScale = 2f)

            val panel = onNodeWithTag("spots.mapPanel").fetchSemanticsNode().boundsInRoot
            val shown = onNodeWithTag("map").fetchSemanticsNode().boundsInRoot
            assertTrue(panel.height <= shown.height * 0.6f + 1f, "panel $panel on map $shown")
            val fit = checkTexts()

            assertTrue("Lake Weiss" in fit.checked, "The picked spot was never measured: ${fit.checked}")
            assertEquals(emptySet(), fit.cutOff)
        }

    @Test
    fun `the map has the apps own zoom buttons and my location under them in one column`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(SpotPickerPreviewData.onMap)

            val controls = mapControls("spots")
            onNodeWithTag("spots.zoomIn").assert(hasContentDescription("Zoom in"))
            onNodeWithTag("spots.zoomOut").assert(hasContentDescription("Zoom out"))
            onNodeWithTag("spots.myLocation").assert(hasContentDescription("My location"))
            val shown = onNodeWithTag("map").fetchSemanticsNode().boundsInRoot
            val covered = checkNotNull(map.covered).calculateBottomPadding().value * PHONE_DENSITY.density
            controls.assertColumnOn(shown, covered, PHONE_DENSITY.density)
        }

    @Test
    fun `zoom in and zoom out ask the map for one level each and my location is still the riders call`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(SpotPickerPreviewData.onMap)

            assertZoomButtonsAskTheMap("spots", map)
            assertEquals(emptyList(), intents)
            onNodeWithTag("spots.myLocation").performClick()

            assertEquals(listOf<SpotPickerIntent>(SpotPickerIntent.Location(MyLocationIntent.Tap)), intents)
        }

    @Test
    fun `russian speakers get the zoom buttons in russian`() =
        runComposeUiTest {
            Locale.setDefault(Locale.forLanguageTag("ru"))
            show(SpotPickerPreviewData.onMap)

            onNodeWithTag("spots.zoomIn").assert(hasContentDescription("Приблизить"))
            onNodeWithTag("spots.zoomOut").assert(hasContentDescription("Отдалить"))
        }

    @Test
    fun `the map draws the position and goes to the rider only while the state says so`() =
        runComposeUiTest {
            show(SpotPickerPreviewData.onMap)
            assertEquals(MyPositionUi(shown = false, centering = false), map.shown?.position)

            show(SpotPickerPreviewData.locating)
            assertEquals(MyPositionUi(shown = true, centering = true, byRider = true), map.shown?.position)
        }

    @Test
    fun `the map tells the screen whether the camera went to the rider`() =
        runComposeUiTest {
            show(SpotPickerPreviewData.locating)

            runOnIdle {
                map.centered(found = true)
                map.centered(found = false)
            }

            assertEquals(
                listOf<SpotPickerIntent>(
                    SpotPickerIntent.Location(MyLocationIntent.Centered(found = true)),
                    SpotPickerIntent.Location(MyLocationIntent.Centered(found = false)),
                ),
                intents,
            )
        }

    @Test
    fun `a position that is off for the app says so and the settings button opens the settings`() =
        runComposeUiTest {
            show(SpotPickerPreviewData.locationOff)

            onNodeWithTag("spots.myLocation.notice")
                .assert(hasText("Location access is turned off for this app in the phone’s settings."))
            onNodeWithTag("spots.myLocation.dismiss").assertDoesNotExist()
            onNodeWithTag("spots.myLocation.settings").assert(hasText("Open settings")).performClick()

            assertEquals(listOf<SpotPickerIntent>(SpotPickerIntent.Location(MyLocationIntent.OpenSettings)), intents)
        }

    @Test
    fun `no position says so and the notice can be closed`() =
        runComposeUiTest {
            show(SpotPickerPreviewData.noPosition)

            onNodeWithTag("spots.myLocation.notice")
                .assert(hasText("Your position is not available. Check that location is turned on on the phone."))
            onNodeWithTag("spots.myLocation.settings").assertDoesNotExist()
            onNodeWithTag("spots.myLocation.dismiss").assert(hasText("Close")).performClick()

            assertEquals(listOf<SpotPickerIntent>(SpotPickerIntent.Location(MyLocationIntent.DismissNotice)), intents)
        }

    @Test
    fun `without a notice about the position the map shows none`() =
        runComposeUiTest {
            show(SpotPickerPreviewData.onMap)

            onNodeWithTag("spots.myLocation.notice").assertDoesNotExist()
        }

    @Test
    fun `russian speakers get the button and the notice in russian`() =
        runComposeUiTest {
            Locale.setDefault(Locale.forLanguageTag("ru"))
            show(SpotPickerPreviewData.locationOff)

            onNodeWithTag("spots.myLocation").assert(hasContentDescription("Моё местоположение"))
            onNodeWithTag("spots.myLocation.notice")
                .assert(hasText("Доступ к местоположению выключен для приложения в настройках телефона."))
            onNodeWithTag("spots.myLocation.settings").assert(hasText("Открыть настройки"))
        }

    @Test
    fun `the controls keep clear of the notices and the floating buttons`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(SpotPickerPreviewData.locationOff.withAChoice())

            val controls = mapControls("spots")
            onNodeWithTag("spots.myLocation.settings").assertIsDisplayed()
            for (tag in listOf("spots.myLocation.notice", "spots.mapPanel", "spots.done", "spots.map")) {
                val other = onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
                assertFalse(controls.column.overlaps(other), "controls ${controls.column} overlap $tag $other")
            }
            val shown = onNodeWithTag("map").fetchSemanticsNode().boundsInRoot
            val covered = checkNotNull(map.covered).calculateBottomPadding().value * PHONE_DENSITY.density
            controls.assertColumnOn(shown, covered, PHONE_DENSITY.density)
        }

    @Test
    fun `at twice the font size the zoom buttons give way and my location keeps clear of all that and no text is cut off`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            // The line under the switch takes two lines and "Create a new spot" stands above "Done": the map is too
            // short for the column of three.
            show(SpotPickerPreviewData.locationOff.withAChoice(), fontScale = 2f)

            onNodeWithTag("spots.zoomIn").assertDoesNotExist()
            onNodeWithTag("spots.zoomOut").assertDoesNotExist()
            val button = onNodeWithTag("spots.myLocation").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertEquals(48f * PHONE_DENSITY.density, button.width, 0.5f)
            assertEquals(48f * PHONE_DENSITY.density, button.height, 0.5f)
            onNodeWithTag("spots.myLocation.settings").assertIsDisplayed()
            for (tag in listOf("spots.choose", "spots.myLocation.notice", "spots.mapPanel", "spots.done", "spots.map")) {
                val other = onNodeWithTag(tag).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                assertFalse(button.overlaps(other), "My location $button overlaps $tag $other")
            }
            assertEquals(emptySet(), checkTexts().cutOff)
        }
}
