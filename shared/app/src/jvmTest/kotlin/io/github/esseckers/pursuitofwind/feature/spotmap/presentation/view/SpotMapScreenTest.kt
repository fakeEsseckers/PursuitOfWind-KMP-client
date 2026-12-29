package io.github.esseckers.pursuitofwind.feature.spotmap.presentation.view

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import io.github.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme
import io.github.esseckers.pursuitofwind.core.location.MyLocationIntent
import io.github.esseckers.pursuitofwind.core.map.MapCameraUi
import io.github.esseckers.pursuitofwind.core.map.MyPositionUi
import io.github.esseckers.pursuitofwind.core.ui.Compass
import io.github.esseckers.pursuitofwind.core.ui.Step
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.PlaceSource
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapIntent
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapState
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.preview.SpotMapPreviewData
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.preview.SpotMapPreviewData.beach
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.preview.SpotMapPreviewData.dune
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.preview.SpotMapPreviewData.saltLagoon
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.preview.SpotMapPreviewData.westOfBeach
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.viewmodel.SpotMapReducer
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.viewmodel.SpotMapResult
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
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The map of spots on the desktop runtime, with a scripted map: what each panel shows and what the map and buttons send. */
@OptIn(ExperimentalTestApi::class)
class SpotMapScreenTest {
    private val intents = mutableListOf<SpotMapIntent>()
    private var backs = 0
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
        state: SpotMapState,
        fontScale: Float = 1f,
    ) {
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                PursuitOfWindTheme(darkTheme = false) {
                    SpotMapScreen(state = state, map = map, onIntent = { intents += it }, onBack = { backs++ })
                }
            }
        }
    }

    @Test
    fun `the map waits for the spots`() =
        runComposeUiTest {
            show(SpotMapPreviewData.loading)

            onNode(hasTestTag("spotmap.loading") and hasContentDescription("Loading the spots…")).assertExists()
            onNodeWithTag("map").assertDoesNotExist()
            assertNull(map.shown)
        }

    @Test
    fun `a new spot starts with the map under a pin that stands still`() =
        runComposeUiTest {
            show(SpotMapPreviewData.placing)

            onNode(isHeading() and hasText("New spot")).assertIsDisplayed()
            onNode(isHeading() and hasText("Where do you launch?")).assertIsDisplayed()
            onNodeWithTag("spotmap.progress").assert(hasContentDescription("Step 1 of 3"))
            onNodeWithTag("spotmap.hint").assert(hasText("Move the map until the pin stands on your beach."))
            assertEquals(SpotMapPreviewData.placing.map, map.shown)
            // The tip of the pin stands on the middle of the free part of the map, which is where the camera looks.
            val shown = onNodeWithTag("map").fetchSemanticsNode().boundsInRoot
            val panel = onNodeWithTag("spotmap.bottom").fetchSemanticsNode().boundsInRoot
            val pin = onNodeWithTag("spotmap.pin").fetchSemanticsNode().boundsInRoot
            assertEquals((shown.top + panel.top) / 2, pin.bottom, 1f)
            assertEquals(shown.center.x, pin.center.x, 1f)
        }

    @Test
    fun `the place under the pin shows as the map moves and is the one that is taken`() =
        runComposeUiTest {
            show(SpotMapPreviewData.placing)
            onNodeWithTag("spotmap.here").assertIsNotEnabled()

            runOnIdle { map.lookAt(GeoPoint(54.61, 8.35)) }
            onNodeWithTag("spotmap.coordinates").assert(hasText("54.610, 8.350"))
            runOnIdle { map.lookAt(beach) }
            onNodeWithTag("spotmap.coordinates").assert(hasText("54.400, 8.600"))
            onNodeWithTag("spotmap.here").assert(hasText("I launch here")).assertIsEnabled().performClick()

            assertEquals(listOf<SpotMapIntent>(SpotMapIntent.PlaceHere(beach)), intents)
        }

    @Test
    fun `from too far out the rider has to zoom in first`() =
        runComposeUiTest {
            show(SpotMapPreviewData.placing)

            runOnIdle { map.lookAt(beach, zoom = 6.0) }

            onNodeWithTag("spotmap.hint").assert(hasText("Zoom in until you can see your beach."))
            onNodeWithTag("spotmap.coordinates").assert(hasText(""))
            onNodeWithTag("spotmap.here").assertIsNotEnabled()
        }

    @Test
    fun `a tap on the map brings that place under the pin`() =
        runComposeUiTest {
            show(SpotMapPreviewData.placing)

            runOnIdle { map.tap(beach) }

            runOnIdle { assertEquals(listOf(beach), map.moves) }
            // A position that comes late does not take the map away from there.
            assertEquals(listOf<SpotMapIntent>(SpotMapIntent.Location(MyLocationIntent.Centered(found = true))), intents)
        }

    @Test
    fun `back at the first step the map returns under the pin`() =
        runComposeUiTest {
            var state by mutableStateOf(SpotMapPreviewData.shored)
            setContent {
                PursuitOfWindTheme(darkTheme = false) { SpotMapScreen(state = state, map = map, onIntent = {}, onBack = {}) }
            }
            onNodeWithTag("spotmap.pin").assertDoesNotExist()

            state = SpotMapPreviewData.moving

            onNodeWithTag("spotmap.pin").assertExists()
            runOnIdle { assertEquals(listOf(dune.location), map.moves) }
        }

    @Test
    fun `back from the coordinates the map is where the rider had moved it`() =
        runComposeUiTest {
            var state by mutableStateOf(SpotMapPreviewData.placing)
            setContent {
                PursuitOfWindTheme(darkTheme = false) { SpotMapScreen(state = state, map = map, onIntent = {}, onBack = {}) }
            }
            runOnIdle { map.lookAt(westOfBeach, zoom = 9.0) }
            // The start of a map that is on screen stays: only the rider and the camera move it.
            runOnIdle { assertEquals(SpotMapPreviewData.placing.map?.start, map.shown?.start) }

            state = SpotMapPreviewData.typing
            onNodeWithTag("map").assertDoesNotExist()
            state = SpotMapPreviewData.placing

            runOnIdle { assertEquals(MapCameraUi(westOfBeach, 9.0), map.shown?.start) }
        }

    @Test
    fun `the two ways to say the place are one choice`() =
        runComposeUiTest {
            show(SpotMapPreviewData.placing)

            onNode(hasText("On the map") and isSelectable()).assertIsSelected()
            onNode(hasText("By coordinates") and isSelectable()).assertIsNotSelected().performClick()

            assertEquals(listOf<SpotMapIntent>(SpotMapIntent.ChooseSource(PlaceSource.COORDINATES)), intents)
        }

    @Test
    fun `the coordinates are typed or pasted on a page without the big map`() =
        runComposeUiTest {
            show(SpotMapPreviewData.typing)

            onNodeWithTag("map").assertDoesNotExist()
            onNode(isHeading() and hasText("Where do you launch?")).assertIsDisplayed()
            onNodeWithTag("spotmap.progress").assert(hasContentDescription("Step 1 of 3"))
            onNodeWithTag("spotmap.next").assertIsNotEnabled()
            onNodeWithTag("spotmap.formats").assertExists()
            onNodeWithTag("spotmap.place").performTextInput("54.4")
            onNodeWithTag("spotmap.paste").assert(hasText("Paste")).performClick()

            assertEquals(listOf(SpotMapIntent.TypePlace("54.4"), SpotMapIntent.PastePlace), intents)
        }

    @Test
    fun `the place that was found shows on a map of its own and leads on`() =
        runComposeUiTest {
            show(SpotMapPreviewData.found)

            onNodeWithTag("spotmap.found").assert(hasAnyDescendant(hasText("Found it. Check that it is on the beach:")))
            onNodeWithTag("spotmap.coordinates").assert(hasText("54.400, 8.600"))
            runOnIdle {
                assertEquals(beach, map.preview?.pin)
                assertEquals(MapCameraUi(beach, MapCameraUi.SPOT_ZOOM), map.preview?.start)
            }
            onNodeWithTag("spotmap.preview").performScrollTo().performClick()
            onNodeWithTag("spotmap.adjust").performScrollTo().performClick()
            onNodeWithTag("spotmap.next").assertIsEnabled().performClick()

            assertEquals(listOf(SpotMapIntent.AdjustOnMap, SpotMapIntent.AdjustOnMap, SpotMapIntent.Next), intents)
        }

    @Test
    fun `the small map waits for a pause in the typing`() =
        runComposeUiTest {
            val typed = GeoPoint(54.4, 8.65)
            var state by mutableStateOf(SpotMapPreviewData.found)
            setContent {
                PursuitOfWindTheme(darkTheme = false) { SpotMapScreen(state = state, map = map, onIntent = {}, onBack = {}) }
            }
            waitForIdle()
            mainClock.autoAdvance = false

            state = SpotMapReducer.reduce(state, SpotMapResult.Placing.Typed("54.4, 8.65"))
            mainClock.advanceTimeBy(200)
            assertEquals(beach, map.preview?.pin)

            mainClock.advanceTimeBy(400)
            assertEquals(typed, map.preview?.pin)
        }

    @Test
    fun `a link that says nothing about its place gets the way to the numbers`() =
        runComposeUiTest {
            show(SpotMapPreviewData.linkWithoutPlace)

            onNodeWithText("This short link has no coordinates in it.", useUnmergedTree = true).assertExists()
            onNodeWithTag("spotmap.help").assert(hasAnyDescendant(isHeading() and hasText("How to get the coordinates")))
            onNodeWithTag("spotmap.next").assertIsNotEnabled()
            onNodeWithTag("spotmap.onMap").performScrollTo().performClick()

            assertEquals(listOf<SpotMapIntent>(SpotMapIntent.ChooseSource(PlaceSource.MAP)), intents)
        }

    @Test
    fun `screen readers hear a map of the spots and pick one from it`() =
        runComposeUiTest {
            show(SpotMapPreviewData.showing)

            val actions = mapActions()
            assertEquals(listOf("Select Dune Point", "Select Nordstrand Bay", "Select Salt Lagoon"), actions.map { it.label })
            runOnIdle {
                actions.last().action()
                map.tapSpot(dune.id)
            }

            assertEquals(listOf<SpotMapIntent>(SpotMapIntent.SelectSpot(saltLagoon.id), SpotMapIntent.SelectSpot(dune.id)), intents)
        }

    @Test
    fun `screen readers can say which way the water is`() =
        runComposeUiTest {
            show(SpotMapPreviewData.shoring)

            val actions = mapActions()
            assertEquals(Compass.entries.size, actions.size)
            assertEquals("Water to the west", actions[Compass.W.ordinal].label)
            runOnIdle { actions[Compass.W.ordinal].action() }

            assertEquals(listOf<SpotMapIntent>(SpotMapIntent.ChooseWater(Compass.W)), intents)
        }

    private fun ComposeUiTest.mapActions(): List<CustomAccessibilityAction> =
        onNodeWithTag("map")
            .assert(hasContentDescription("Map of spots"))
            .fetchSemanticsNode()
            .config[SemanticsActions.CustomActions]

    @Test
    fun `the map keeps its credits clear of the panel`() =
        runComposeUiTest {
            show(SpotMapPreviewData.shored)

            val panel = onNodeWithTag("spotmap.bottom").fetchSemanticsNode().size.height
            val covered = runOnIdle { map.covered?.calculateBottomPadding() }
            assertEquals(with(density) { panel.toDp() }, covered)
        }

    @Test
    fun `the second step asks where the water is`() =
        runComposeUiTest {
            show(SpotMapPreviewData.shoring)

            onNodeWithTag("spotmap.progress").assert(hasContentDescription("Step 2 of 3"))
            onNode(isHeading() and hasText("Where is the water?")).assertIsDisplayed()
            onNodeWithTag("spotmap.source").assertDoesNotExist()
            onNodeWithTag("spotmap.zoomIn").assertDoesNotExist()
            onNodeWithTag("spotmap.next").performScrollTo().assertIsNotEnabled()
            runOnIdle { map.tap(westOfBeach) }

            assertEquals(listOf<SpotMapIntent>(SpotMapIntent.TapWater(westOfBeach)), intents)
        }

    @Test
    fun `the water says which winds are good and leads on`() =
        runComposeUiTest {
            show(SpotMapPreviewData.shored)

            onNodeWithTag("spotmap.water").assert(hasAnyDescendant(hasText("Water to the west")))
            onNodeWithTag("spotmap.legend").assert(hasAnyDescendant(hasText("Wind from this side: you can ride")))
            onNodeWithTag("spotmap.next").performScrollTo().assertIsEnabled().performClick()

            assertEquals(listOf<SpotMapIntent>(SpotMapIntent.Next), intents)
        }

    @Test
    fun `the last step takes the name and the drive and saves`() =
        runComposeUiTest {
            show(SpotMapPreviewData.named)

            onNodeWithTag("spotmap.progress").assert(hasContentDescription("Step 3 of 3"))
            onNode(isHeading() and hasText("What do you call it?")).assertExists()
            onNodeWithTag("spotmap.move").assertDoesNotExist()
            onNodeWithTag("spotmap.drive").performScrollTo().assert(hasAnyDescendant(hasText("1 h")))
            onNodeWithContentDescription("Longer drive to Sand Spit").performClick()
            onNodeWithTag("spotmap.save")
                .performScrollTo()
                .assert(hasText("Save and see if it’s worth going"))
                .assertIsEnabled()
                .performClick()

            assertEquals(listOf(SpotMapIntent.ChangeDrive(Step.UP), SpotMapIntent.Save), intents)
        }

    @Test
    fun `without a name there is nothing to save`() =
        runComposeUiTest {
            show(SpotMapPreviewData.naming)

            onNodeWithTag("spotmap.save").performScrollTo().assertIsNotEnabled()
            // The way to nowhere in particular: there is no name to say yet.
            onNodeWithContentDescription("Longer drive").assertExists()
        }

    @Test
    fun `a failed save says why`() =
        runComposeUiTest {
            show(SpotMapPreviewData.saveFailed)

            onNodeWithTag("spotmap.error").performScrollTo().assert(hasText("No connection. Check your internet and try again."))
        }

    @Test
    fun `a spot near the pin is offered first`() =
        runComposeUiTest {
            show(SpotMapPreviewData.nearby)

            onNodeWithTag("spotmap.nearby").assert(hasText("Nordstrand Bay is 300 m from here. Is it the same spot?"))
            onNodeWithTag("spotmap.useNearby").assert(hasText("Yes, it’s Nordstrand Bay")).performClick()
            onNodeWithTag("spotmap.newHere").performClick()

            assertEquals(listOf(SpotMapIntent.UseNearby, SpotMapIntent.AddHere), intents)
        }

    @Test
    fun `a map opened on a spot says what it shows and a spot on it can be changed`() =
        runComposeUiTest {
            show(SpotMapPreviewData.showing)

            onNode(isHeading() and hasText("Spots on the map")).assertIsDisplayed()
            onNodeWithTag("spotmap.panel").assert(hasAnyDescendant(isHeading() and hasText("Salt Lagoon")))
            onNodeWithTag("spotmap.edit").assert(hasText("Change")).performClick()

            assertEquals(listOf<SpotMapIntent>(SpotMapIntent.EditSelected), intents)
        }

    @Test
    fun `a spot being changed has its name and drive and can be moved`() =
        runComposeUiTest {
            show(SpotMapPreviewData.editing)

            onNode(isHeading() and hasText("Change the spot")).assertIsDisplayed()
            onNodeWithTag("spotmap.progress").assertDoesNotExist()
            onNodeWithTag("spotmap.name").assert(hasText("Dune Point"))
            onNodeWithTag("spotmap.drive").performScrollTo().assert(hasAnyDescendant(hasText("1 h")))
            onNodeWithContentDescription("Shorter drive to Dune Point").performClick()
            onNodeWithTag("spotmap.move").performScrollTo().assert(hasText("Change the place and the water")).performClick()
            onNodeWithTag("spotmap.save").performScrollTo().assert(hasText("Save"))

            assertEquals(listOf(SpotMapIntent.ChangeDrive(Step.DOWN), SpotMapIntent.MovePlace), intents)
        }

    @Test
    fun `a map that did not load says so and loads again`() =
        runComposeUiTest {
            show(SpotMapPreviewData.offline)
            runOnIdle { map.baseMap(loaded = false) }

            onNodeWithTag("spotmap.basemap.notice").assert(hasText("The map did not load. Check your connection."))
            onNodeWithTag("spotmap.basemap.retry").performClick()

            assertEquals(listOf(SpotMapIntent.BaseMap(loaded = false), SpotMapIntent.RetryBaseMap), intents)
        }

    @Test
    fun `old spots say so and their notice fetches them again`() =
        runComposeUiTest {
            show(SpotMapPreviewData.offline)

            onNodeWithTag("spotmap.retry").performClick()

            assertEquals(listOf<SpotMapIntent>(SpotMapIntent.Refresh), intents)
        }

    @Test
    fun `the bar has a way back and no refresh button`() =
        runComposeUiTest {
            show(SpotMapPreviewData.placing)

            onNodeWithContentDescription("Back").performClick()
            assertEquals(1, backs)
            onNodeWithContentDescription("Refresh").assertDoesNotExist()
        }

    @Test
    fun `russian speakers get the map in russian`() =
        runComposeUiTest {
            Locale.setDefault(Locale.forLanguageTag("ru"))
            show(SpotMapPreviewData.shored)

            onNode(isHeading() and hasText("Новый спот")).assertIsDisplayed()
            onNode(isHeading() and hasText("Где вода?")).assertIsDisplayed()
            onNodeWithTag("spotmap.progress").assert(hasContentDescription("Шаг 2 из 3"))
            onNodeWithTag("spotmap.water").assert(hasAnyDescendant(hasText("Вода на западе")))
        }

    @Test
    fun `the panel leaves room for the map and no text is cut off at twice the font size`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(SpotMapPreviewData.saveFailed, fontScale = 2f)

            val panel = onNodeWithTag("spotmap.bottom").fetchSemanticsNode().boundsInRoot
            val screen = onNodeWithTag("map").fetchSemanticsNode().boundsInRoot
            assertTrue(panel.height <= screen.height * 0.6f + 1f, "panel $panel on map $screen")
            assertReadable(
                listOf("spotmap.question", "spotmap.name", "spotmap.drive", "spotmap.error", "spotmap.save"),
                last = "Save and see if it’s worth going",
            )
        }

    @Test
    fun `no step cuts its text off at twice the font size`() {
        val steps =
            mapOf(
                SpotMapPreviewData.placing to (listOf("spotmap.question", "spotmap.hint", "spotmap.here") to "I launch here"),
                SpotMapPreviewData.shored to (listOf("spotmap.question", "spotmap.legend", "spotmap.next") to "Next"),
                SpotMapPreviewData.editing to (listOf("spotmap.name", "spotmap.drive", "spotmap.save") to "Drive from home"),
                SpotMapPreviewData.found to (listOf("spotmap.question", "spotmap.paste", "spotmap.formats") to "Paste"),
                SpotMapPreviewData.linkWithoutPlace to (listOf("spotmap.help", "spotmap.onMap") to "It’s easier to find on the map"),
            )
        for ((state, parts) in steps) {
            runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
                show(state, fontScale = 2f)

                assertReadable(parts.first, last = parts.second)
            }
        }
    }

    /** Brings each part in ([tags]), since they scroll, and measures its text; [last] is one that has to have been measured. */
    private fun ComposeUiTest.assertReadable(
        tags: List<String>,
        last: String,
    ) {
        val checked = mutableSetOf<String>()
        val cutOff = mutableSetOf<String>()
        tags.forEach { tag ->
            onNodeWithTag(tag).performScrollTo()
            val fit = checkTexts()
            checked += fit.checked
            cutOff += fit.cutOff
        }
        assertTrue(last in checked, "$last was never measured: $checked")
        assertEquals(emptySet(), cutOff)
    }

    @Test
    fun `the map has the apps own zoom buttons and my location under them in one column`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(SpotMapPreviewData.placing)

            val controls = mapControls("spotmap")
            onNodeWithTag("spotmap.zoomIn").assert(hasContentDescription("Zoom in"))
            onNodeWithTag("spotmap.zoomOut").assert(hasContentDescription("Zoom out"))
            onNodeWithTag("spotmap.myLocation").assert(hasContentDescription("My location"))
            val shown = onNodeWithTag("map").fetchSemanticsNode().boundsInRoot
            val covered = checkNotNull(map.covered).calculateBottomPadding().value * PHONE_DENSITY.density
            controls.assertColumnOn(shown, covered, PHONE_DENSITY.density)
        }

    @Test
    fun `zoom in and zoom out ask the map for one level each and my location is still the riders call`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(SpotMapPreviewData.placing)

            assertZoomButtonsAskTheMap("spotmap", map)
            assertEquals(emptyList(), intents)
            onNodeWithTag("spotmap.myLocation").performClick()

            assertEquals(listOf<SpotMapIntent>(SpotMapIntent.Location(MyLocationIntent.Tap)), intents)
        }

    @Test
    fun `russian speakers get the zoom buttons in russian`() =
        runComposeUiTest {
            Locale.setDefault(Locale.forLanguageTag("ru"))
            show(SpotMapPreviewData.placing)

            onNodeWithTag("spotmap.zoomIn").assert(hasContentDescription("Приблизить"))
            onNodeWithTag("spotmap.zoomOut").assert(hasContentDescription("Отдалить"))
        }

    @Test
    fun `the map draws the position and goes to the rider only while the state says so`() =
        runComposeUiTest {
            show(SpotMapPreviewData.placing)
            assertEquals(MyPositionUi(shown = false, centering = false), map.shown?.position)

            show(SpotMapPreviewData.locating)
            assertEquals(MyPositionUi(shown = true, centering = true, byRider = true), map.shown?.position)
        }

    @Test
    fun `the map tells the screen whether the camera went to the rider`() =
        runComposeUiTest {
            show(SpotMapPreviewData.locating)

            runOnIdle {
                map.centered(found = true)
                map.centered(found = false)
            }

            assertEquals(
                listOf<SpotMapIntent>(
                    SpotMapIntent.Location(MyLocationIntent.Centered(found = true)),
                    SpotMapIntent.Location(MyLocationIntent.Centered(found = false)),
                ),
                intents,
            )
        }

    @Test
    fun `a position that is off for the app says so and the settings button opens the settings`() =
        runComposeUiTest {
            show(SpotMapPreviewData.locationOff)

            onNodeWithTag("spotmap.myLocation.notice")
                .assert(hasText("Location access is turned off for this app in the phone’s settings."))
            onNodeWithTag("spotmap.myLocation.dismiss").assertDoesNotExist()
            onNodeWithTag("spotmap.myLocation.settings").assert(hasText("Open settings")).performClick()

            assertEquals(listOf<SpotMapIntent>(SpotMapIntent.Location(MyLocationIntent.OpenSettings)), intents)
        }

    @Test
    fun `no position says so and the notice can be closed`() =
        runComposeUiTest {
            show(SpotMapPreviewData.noPosition)

            onNodeWithTag("spotmap.myLocation.notice")
                .assert(hasText("Your position is not available. Check that location is turned on on the phone."))
            onNodeWithTag("spotmap.myLocation.settings").assertDoesNotExist()
            onNodeWithTag("spotmap.myLocation.dismiss").assert(hasText("Close")).performClick()

            assertEquals(listOf<SpotMapIntent>(SpotMapIntent.Location(MyLocationIntent.DismissNotice)), intents)
        }

    @Test
    fun `without a notice about the position the map shows none`() =
        runComposeUiTest {
            show(SpotMapPreviewData.placing)

            onNodeWithTag("spotmap.myLocation.notice").assertDoesNotExist()
        }

    @Test
    fun `russian speakers get the button and the notice in russian`() =
        runComposeUiTest {
            Locale.setDefault(Locale.forLanguageTag("ru"))
            show(SpotMapPreviewData.locationOff)

            onNodeWithTag("spotmap.myLocation").assert(hasContentDescription("Моё местоположение"))
            onNodeWithTag("spotmap.myLocation.notice")
                .assert(hasText("Доступ к местоположению выключен для приложения в настройках телефона."))
            onNodeWithTag("spotmap.myLocation.settings").assert(hasText("Открыть настройки"))
        }

    @Test
    fun `the controls keep clear of the notices and the floating buttons and no text is cut off at twice the font size`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(SpotMapPreviewData.locationOff, fontScale = 2f)

            val controls = mapControls("spotmap")
            onNodeWithTag("spotmap.myLocation.settings").assertIsDisplayed()
            for (tag in listOf("spotmap.myLocation.notice", "spotmap.bottom")) {
                val other = onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
                assertFalse(controls.column.overlaps(other), "controls ${controls.column} overlap $tag $other")
            }
            val shown = onNodeWithTag("map").fetchSemanticsNode().boundsInRoot
            val covered = checkNotNull(map.covered).calculateBottomPadding().value * PHONE_DENSITY.density
            controls.assertColumnOn(shown, covered, PHONE_DENSITY.density)
            assertEquals(emptySet(), checkTexts().cutOff)
        }

    @Test
    fun `on a phone on its side under the panel the zoom buttons give way and my location stays clear of it`() =
        runSkikoComposeUiTest(size = Size(PHONE_SIZE.height, PHONE_SIZE.width), density = PHONE_DENSITY) {
            show(SpotMapPreviewData.locationOff)

            onNodeWithTag("spotmap.bottom").assertIsDisplayed()
            onNodeWithTag("spotmap.zoomIn").assertDoesNotExist()
            onNodeWithTag("spotmap.zoomOut").assertDoesNotExist()
            val button = onNodeWithTag("spotmap.myLocation").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val panel = onNodeWithTag("spotmap.bottom").fetchSemanticsNode().boundsInRoot
            assertEquals(48f * PHONE_DENSITY.density, button.width, 0.5f)
            assertEquals(48f * PHONE_DENSITY.density, button.height, 0.5f)
            assertFalse(button.overlaps(panel), "button $button overlaps the panel $panel")
        }
}
