package io.github.esseckers.pursuitofwind.feature.spotmap.presentation.view

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import io.github.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme
import io.github.esseckers.pursuitofwind.core.location.MyLocationIntent
import io.github.esseckers.pursuitofwind.core.map.MyPositionUi
import io.github.esseckers.pursuitofwind.core.ui.Step
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapIntent
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapState
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.preview.SpotMapPreviewData
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.preview.SpotMapPreviewData.beach
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.preview.SpotMapPreviewData.saltLagoon
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.preview.SpotMapPreviewData.westOfBeach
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
    fun `the map gets the spots and says how to add one`() =
        runComposeUiTest {
            show(SpotMapPreviewData.browsing)

            onNode(isHeading() and hasText("Spots on the map")).assertIsDisplayed()
            val hint = "Long-press the beach where you launch to add a spot, or tap a spot to add it to yours."
            onNodeWithTag("spotmap.hint").assert(hasAnyDescendant(hasText(hint)))
            assertEquals(SpotMapPreviewData.browsing.map, map.shown)
        }

    @Test
    fun `presses, taps and spots on the map become intents`() =
        runComposeUiTest {
            show(SpotMapPreviewData.browsing)

            runOnIdle {
                map.longPress(beach)
                map.tap(westOfBeach)
                map.tapSpot(saltLagoon.id)
            }

            assertEquals(
                listOf(SpotMapIntent.LongPress(beach), SpotMapIntent.Tap(westOfBeach), SpotMapIntent.SelectSpot(saltLagoon.id)),
                intents,
            )
        }

    @Test
    fun `screen readers hear the map and pick its spots from it`() =
        runComposeUiTest {
            show(SpotMapPreviewData.browsing)

            val actions =
                onNodeWithTag(
                    "map",
                ).assert(hasContentDescription("Map of spots")).fetchSemanticsNode().config[SemanticsActions.CustomActions]
            assertEquals(listOf("Select Dune Point", "Select Nordstrand Bay", "Select Salt Lagoon"), actions.map { it.label })
            runOnIdle { actions.last().action() }

            assertEquals(listOf<SpotMapIntent>(SpotMapIntent.SelectSpot(saltLagoon.id)), intents)
        }

    @Test
    fun `the map keeps its credits clear of the panel`() =
        runComposeUiTest {
            show(SpotMapPreviewData.placed)

            val panel = onNodeWithTag("spotmap.bottom").fetchSemanticsNode().size.height
            val covered = runOnIdle { map.covered?.calculateBottomPadding() }
            assertEquals(with(density) { panel.toDp() }, covered)
        }

    @Test
    fun `a pin asks for the water and cannot be saved yet`() =
        runComposeUiTest {
            show(SpotMapPreviewData.pinned)

            onNodeWithTag(
                "spotmap.water",
            ).assert(
                hasAnyDescendant(
                    hasText("Now tap the water next to the pin, where you go in. That tells the app which winds are safe to ride here."),
                ),
            )
            onNodeWithTag("spotmap.save").performScrollTo().assertIsNotEnabled()
            onNodeWithTag("spotmap.cancel").performScrollTo().performClick()

            assertEquals(listOf<SpotMapIntent>(SpotMapIntent.Cancel), intents)
        }

    @Test
    fun `a placed spot says where its water is and saves with its drive`() =
        runComposeUiTest {
            show(SpotMapPreviewData.placed)

            onNodeWithTag("spotmap.water").assert(hasAnyDescendant(hasText("Water to the west")))
            onNodeWithTag("spotmap.legend").assert(hasAnyDescendant(hasText("Wind from the green side: you can ride")))
            onNodeWithTag("spotmap.drive").performScrollTo().assert(hasAnyDescendant(hasText("1 h")))
            onNodeWithContentDescription("Longer drive to Sand Spit").performClick()
            onNodeWithTag("spotmap.save").performScrollTo().assertIsEnabled().performClick()

            assertEquals(listOf(SpotMapIntent.ChangeDrive(Step.UP), SpotMapIntent.Save), intents)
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
    fun `someone else's spot can be followed but not changed`() =
        runComposeUiTest {
            show(SpotMapPreviewData.selected)

            onNode(isHeading() and hasText("Salt Lagoon")).assertIsDisplayed()
            onNodeWithTag("spotmap.edit").assertDoesNotExist()
            onNodeWithTag("spotmap.follow").performScrollTo().assert(hasText("Add to my spots")).performClick()

            assertEquals(listOf<SpotMapIntent>(SpotMapIntent.Follow), intents)
        }

    @Test
    fun `the rider's own spot, already followed, can be changed`() =
        runComposeUiTest {
            show(SpotMapPreviewData.selectedMine)

            onNodeWithTag("spotmap.panel").assert(hasAnyDescendant(hasText("In your spots")))
            onNodeWithTag("spotmap.follow").assertDoesNotExist()
            onNodeWithTag("spotmap.edit").performClick()

            assertEquals(listOf<SpotMapIntent>(SpotMapIntent.EditSelected), intents)
        }

    @Test
    fun `a spot being changed has its drive and no cancel`() =
        runComposeUiTest {
            show(SpotMapPreviewData.editing)

            onNode(isHeading() and hasText("Change the spot")).assertIsDisplayed()
            onNodeWithTag("spotmap.water").assert(hasAnyDescendant(hasText("Water to the northwest")))
            onNodeWithTag("spotmap.drive").performScrollTo().assert(hasAnyDescendant(hasText("1 h")))
            onNodeWithContentDescription("Longer drive to Dune Point").performClick()
            onNodeWithContentDescription("Shorter drive to Dune Point").performClick()
            onNodeWithTag("spotmap.cancel").assertDoesNotExist()

            assertEquals(listOf<SpotMapIntent>(SpotMapIntent.ChangeDrive(Step.UP), SpotMapIntent.ChangeDrive(Step.DOWN)), intents)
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
    fun `the save button stands clear of what is above it`() =
        runComposeUiTest {
            show(SpotMapPreviewData.editing)

            val above =
                listOf("spotmap.name", "spotmap.drive", "spotmap.error").mapNotNull { tag ->
                    onAllNodes(hasTestTag(tag))
                        .fetchSemanticsNodes()
                        .firstOrNull()
                        ?.boundsInRoot
                        ?.bottom
                }
            val save = onNodeWithTag("spotmap.save").fetchSemanticsNode().boundsInRoot
            val gap = with(density) { (save.top - above.max()).toDp() }

            assertTrue(gap >= 15.9.dp, "The save button is $gap below the form")
        }

    @Test
    fun `the bar has a way back and no refresh button`() =
        runComposeUiTest {
            show(SpotMapPreviewData.browsing)

            onNodeWithContentDescription("Back").assertExists()
            onNodeWithContentDescription("Refresh").assertDoesNotExist()
        }

    @Test
    fun `russian speakers get the map in russian`() =
        runComposeUiTest {
            Locale.setDefault(Locale.forLanguageTag("ru"))
            show(SpotMapPreviewData.placed)

            onNode(isHeading() and hasText("Споты на карте")).assertIsDisplayed()
            onNodeWithTag("spotmap.water").assert(hasAnyDescendant(hasText("Вода на западе")))
        }

    @Test
    fun `the panel leaves room for the map and no text is cut off at twice the font size`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(SpotMapPreviewData.saveFailed, fontScale = 2f)

            val panel = onNodeWithTag("spotmap.bottom").fetchSemanticsNode().boundsInRoot
            val screen = onNodeWithTag("map").fetchSemanticsNode().boundsInRoot
            assertTrue(panel.height <= screen.height * 0.6f + 1f, "panel $panel on map $screen")
            val checked = mutableSetOf<String>()
            val cutOff = mutableSetOf<String>()
            // The panel scrolls, so bring each part in before measuring its text.
            listOf("spotmap.water", "spotmap.name", "spotmap.drive", "spotmap.error", "spotmap.cancel").forEach { tag ->
                onNodeWithTag(tag).performScrollTo()
                val fit = checkTexts()
                checked += fit.checked
                cutOff += fit.cutOff
            }

            assertTrue("Cancel" in checked, "The end of the panel was never measured: $checked")
            assertEquals(emptySet(), cutOff)
        }

    @Test
    fun `the form that changes a spot with its drive is not cut off at twice the font size`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(SpotMapPreviewData.editing, fontScale = 2f)

            val checked = mutableSetOf<String>()
            val cutOff = mutableSetOf<String>()
            listOf("spotmap.water", "spotmap.name", "spotmap.drive", "spotmap.save").forEach { tag ->
                onNodeWithTag(tag).performScrollTo()
                val fit = checkTexts()
                checked += fit.checked
                cutOff += fit.cutOff
            }

            assertTrue("Drive from home" in checked, "The drive was never measured: $checked")
            assertEquals(emptySet(), cutOff)
        }

    @Test
    fun `the map has the apps own zoom buttons and my location under them in one column`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(SpotMapPreviewData.browsing)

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
            show(SpotMapPreviewData.browsing)

            assertZoomButtonsAskTheMap("spotmap", map)
            assertEquals(emptyList(), intents)
            onNodeWithTag("spotmap.myLocation").performClick()

            assertEquals(listOf<SpotMapIntent>(SpotMapIntent.Location(MyLocationIntent.Tap)), intents)
        }

    @Test
    fun `russian speakers get the zoom buttons in russian`() =
        runComposeUiTest {
            Locale.setDefault(Locale.forLanguageTag("ru"))
            show(SpotMapPreviewData.browsing)

            onNodeWithTag("spotmap.zoomIn").assert(hasContentDescription("Приблизить"))
            onNodeWithTag("spotmap.zoomOut").assert(hasContentDescription("Отдалить"))
        }

    @Test
    fun `the map draws the position and goes to the rider only while the state says so`() =
        runComposeUiTest {
            show(SpotMapPreviewData.browsing)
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
            show(SpotMapPreviewData.browsing)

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
