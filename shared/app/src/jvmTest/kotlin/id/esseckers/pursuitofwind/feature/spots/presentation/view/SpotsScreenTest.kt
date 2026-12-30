package id.esseckers.pursuitofwind.feature.spots.presentation.view

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHasNoClickAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import id.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme
import id.esseckers.pursuitofwind.core.map.MapCameraUi
import id.esseckers.pursuitofwind.core.ui.Step
import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsIntent
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsTab
import id.esseckers.pursuitofwind.feature.spots.presentation.preview.SpotsPreviewData
import id.esseckers.pursuitofwind.testing.PHONE_DENSITY
import id.esseckers.pursuitofwind.testing.PHONE_SIZE
import id.esseckers.pursuitofwind.testing.ScriptedSpotMap
import id.esseckers.pursuitofwind.testing.checkTexts
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The Spots tab on the desktop runtime: what each state shows, what its controls send, and how it reads. */
@OptIn(ExperimentalTestApi::class)
class SpotsScreenTest {
    private val intents = mutableListOf<SpotsIntent>()
    private val systemLocale = Locale.getDefault()
    private val saltLagoon = SpotId("salt-lagoon")
    private val map = ScriptedSpotMap()

    @BeforeTest
    fun english() {
        Locale.setDefault(Locale.ENGLISH)
    }

    @AfterTest
    fun restoreLocale() {
        Locale.setDefault(systemLocale)
    }

    private fun clickLabel(label: String) =
        SemanticsMatcher("click label is '$label'") { it.config.getOrNull(SemanticsActions.OnClick)?.label == label }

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

    private fun ComposeUiTest.scrollTo(tag: String) {
        onNodeWithTag("myspots.list").performScrollToNode(hasTestTag(tag))
    }

    @Test
    fun `each spot reads as a heading with its drive`() =
        runComposeUiTest {
            show(SpotsPreviewData.ready)

            onNode(isHeading() and hasText("Spots")).assertIsDisplayed()
            scrollTo("myspots.card.nordstrand-bay")
            onNode(isHeading() and hasText("Nordstrand Bay")).assertIsDisplayed()
            onNodeWithTag("myspots.drive.nordstrand-bay").assert(hasText("2 h"))
            scrollTo("myspots.card.salt-lagoon")
            onNodeWithTag("myspots.drive.salt-lagoon").assert(hasText("2 h 40 min"))
            scrollTo("myspots.card.lake-weiss")
            onNodeWithTag("myspots.card.lake-weiss").assert(hasAnyDescendant(hasText("Lake Weiss")))
        }

    @Test
    fun `what a card offers is named after its spot and sends its intent`() =
        runComposeUiTest {
            show(SpotsPreviewData.ready)

            scrollTo("myspots.card.salt-lagoon")
            onNodeWithTag("myspots.open.salt-lagoon")
                .assert(hasText("Hourly forecast"))
                .assert(clickLabel("Open the forecast for Salt Lagoon"))
                .performClick()
            onNodeWithTag("myspots.route.salt-lagoon").assert(hasContentDescription("Show the route to Salt Lagoon in maps")).performClick()
            onNodeWithTag("myspots.share.salt-lagoon").assert(hasContentDescription("Share Salt Lagoon")).performClick()
            onNodeWithContentDescription("Longer drive to Salt Lagoon").performClick()
            onNodeWithTag("myspots.menu.salt-lagoon").assert(hasContentDescription("More for Salt Lagoon")).performClick()
            onNodeWithTag("myspots.change.salt-lagoon").assert(hasText("Change the spot")).performClick()
            onNodeWithTag("myspots.change.salt-lagoon").assertDoesNotExist()
            onNodeWithTag("myspots.menu.salt-lagoon").performClick()
            onNodeWithTag("myspots.remove.salt-lagoon").assert(hasText("Delete the spot")).performClick()
            onNodeWithTag("myspots.remove.salt-lagoon").assertDoesNotExist()
            onNodeWithTag("myspots.add").performClick()

            assertEquals(
                listOf(
                    SpotsIntent.OpenSpot(saltLagoon),
                    SpotsIntent.Route(saltLagoon),
                    SpotsIntent.Share(saltLagoon),
                    SpotsIntent.ChangeDrive(saltLagoon, Step.UP),
                    SpotsIntent.Change(saltLagoon),
                    SpotsIntent.AskToRemove(saltLagoon),
                    SpotsIntent.AddSpot,
                ),
                intents,
            )
        }

    @Test
    fun `the switch on the map takes a spot out of the forecast and into it`() =
        runComposeUiTest {
            show(SpotsPreviewData.all)

            onNodeWithTag("myspots.forecast.lake-weiss")
                .assert(hasText("To forecast"))
                .assert(hasContentDescription("Lake Weiss in the daily forecast"))
                .assertIsNotSelected()
                .performClick()
            scrollTo("myspots.card.salt-lagoon")
            onNodeWithTag("myspots.forecast.salt-lagoon").assert(hasText("In forecast")).assertIsSelected().performClick()

            assertEquals(
                listOf<SpotsIntent>(
                    SpotsIntent.SetInForecast(SpotId("lake-weiss"), inForecast = true),
                    SpotsIntent.SetInForecast(saltLagoon, inForecast = false),
                ),
                intents,
            )
        }

    @Test
    fun `a tap just beside the switch is for the switch and not for the map behind it`() =
        runComposeUiTest {
            show(SpotsPreviewData.ready)

            onNodeWithTag("myspots.forecast.lake-weiss").performTouchInput { click(Offset(centerX, 2f)) }
            onNodeWithTag("myspots.forecast.lake-weiss").performTouchInput { click(Offset(centerX, height - 2f)) }

            assertEquals<List<SpotsIntent>>(List(2) { SpotsIntent.SetInForecast(SpotId("lake-weiss"), inForecast = false) }, intents)
        }

    @Test
    fun `each list keeps its place while the rider turns between the two`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            var state by mutableStateOf(SpotsPreviewData.ready)
            setContent { PursuitOfWindTheme(darkTheme = false) { SpotsScreen(state = state, map = map, onIntent = {}) } }
            scrollTo("myspots.card.salt-lagoon")
            val before = onNodeWithTag("myspots.card.salt-lagoon").fetchSemanticsNode().positionInRoot

            state = SpotsPreviewData.all
            onNodeWithTag("myspots.card.lake-weiss").assertIsDisplayed()
            state = SpotsPreviewData.ready

            assertEquals(before, onNodeWithTag("myspots.card.salt-lagoon").fetchSemanticsNode().positionInRoot)
        }

    @Test
    fun `in the dark theme the small map is dark too`() =
        runComposeUiTest {
            setContent { PursuitOfWindTheme(darkTheme = true) { SpotsScreen(state = SpotsPreviewData.ready, map = map, onIntent = {}) } }

            assertTrue(assertNotNull(map.preview).dark)
        }

    @Test
    fun `a failed pull says so also when no spot is in the forecast`() =
        runComposeUiTest {
            show(SpotsPreviewData.noneInForecastOffline)

            onNodeWithTag("myspots.notice").assert(hasText("No connection. Showing the saved list of spots."))
            onNodeWithTag("myspots.showAll").assertExists()
        }

    @Test
    fun `the small map shows the place without credits and a tap on it opens the spot`() =
        runComposeUiTest {
            show(SpotsPreviewData.removal.copy(removal = null))

            scrollTo("myspots.card.salt-lagoon")
            onNodeWithTag("myspots.map.salt-lagoon").assert(clickLabel("Open the forecast for Salt Lagoon")).performClick()

            assertEquals(listOf<SpotsIntent>(SpotsIntent.OpenSpot(saltLagoon)), intents)
            val shown = assertNotNull(map.preview)
            assertTrue(shown.preview && !shown.dark && !shown.credits)
            assertEquals(MapCameraUi.SPOT_ZOOM, shown.start.zoom)
        }

    @Test
    fun `one line under the list names the sources of the small maps and a tap on it opens their licence`() =
        runComposeUiTest {
            show(SpotsPreviewData.ready)

            scrollTo("myspots.mapSource")
            onNodeWithTag("myspots.mapSource")
                .assertIsDisplayed()
                .assert(hasText("Maps: OpenFreeMap © OpenMapTiles.org, data from OpenStreetMap"))
                .assert(clickLabel("open the licence of the map data"))
                .performClick()

            assertEquals(listOf<SpotsIntent>(SpotsIntent.OpenMapSource), intents)
        }

    @Test
    fun `the tabs turn between the forecast and all spots and there is no refresh button`() =
        runComposeUiTest {
            show(SpotsPreviewData.ready)

            onNodeWithTag("myspots.tab.IN_FORECAST").assert(hasText("In forecast")).assertIsSelected()
            onNodeWithTag("myspots.tab.ALL").assert(hasText("All spots")).assertIsNotSelected().performClick()
            onNodeWithContentDescription("Refresh").assertDoesNotExist()

            assertEquals(listOf<SpotsIntent>(SpotsIntent.ShowTab(SpotsTab.ALL)), intents)
        }

    @Test
    fun `with no spot in the forecast the first tab leads to all of them`() =
        runComposeUiTest {
            show(SpotsPreviewData.noneInForecast)

            onNodeWithTag("myspots.noneInForecast").assert(hasAnyDescendant(hasText("No spot in the forecast")))
            onNodeWithTag("myspots.showAll").performClick()

            assertEquals(listOf<SpotsIntent>(SpotsIntent.ShowTab(SpotsTab.ALL)), intents)
        }

    @Test
    fun `deleting a spot asks first by its name`() =
        runComposeUiTest {
            show(SpotsPreviewData.removal)

            onNodeWithText("Delete Salt Lagoon?").assertIsDisplayed()
            onNodeWithTag("myspots.removeDialog.cancel").performClick()
            onNodeWithTag("myspots.removeDialog.confirm").performClick()

            assertEquals(listOf(SpotsIntent.KeepSpot, SpotsIntent.Remove(saltLagoon)), intents)
        }

    @Test
    fun `a change on its way says so and keeps the card's height`() =
        runComposeUiTest {
            var state by mutableStateOf(SpotsPreviewData.ready)
            setContent { PursuitOfWindTheme(darkTheme = false) { SpotsScreen(state = state, map = map, onIntent = {}) } }
            scrollTo("myspots.card.salt-lagoon")
            val idle = onNodeWithTag("myspots.card.salt-lagoon").fetchSemanticsNode().size.height

            state = SpotsPreviewData.saving

            onNodeWithTag("myspots.saving.salt-lagoon").assert(hasContentDescription("Saving…"))
            onNodeWithTag("myspots.drive.salt-lagoon").assert(hasText("2 h 55 min"))
            assertEquals(idle, onNodeWithTag("myspots.card.salt-lagoon").fetchSemanticsNode().size.height)
        }

    @Test
    fun `a spot coming back after undo says so and offers nothing until it is added`() =
        runComposeUiTest {
            show(SpotsPreviewData.restoring)

            scrollTo("myspots.card.nordstrand-bay")
            onNodeWithTag("myspots.saving.nordstrand-bay").assert(hasContentDescription("Restoring…"))
            // The map is only a picture until then.
            onNodeWithTag("myspots.map.nordstrand-bay").assertHasNoClickAction()
            val offered = listOf("open", "route", "share", "menu", "forecast", "drive")
            for (link in offered) {
                onNodeWithTag("myspots.$link.nordstrand-bay").assertDoesNotExist()
            }
        }

    @Test
    fun `with no spots the message offers to add one`() =
        runComposeUiTest {
            show(SpotsPreviewData.empty)

            onNodeWithTag("myspots.empty").assert(hasAnyDescendant(hasText("No spots yet")))
            onNodeWithTag("myspots.add").assertDoesNotExist()
            onNodeWithTag("myspots.addFirst").performClick()

            assertEquals(listOf<SpotsIntent>(SpotsIntent.AddSpot), intents)
        }

    @Test
    fun `offline the saved spots stay with a notice and errors offer a retry`() =
        runComposeUiTest {
            show(SpotsPreviewData.offline)

            onNodeWithTag("myspots.notice").assert(hasText("No connection. Showing the saved list of spots."))
            onNodeWithTag("myspots.retry").performClick()

            assertEquals(listOf<SpotsIntent>(SpotsIntent.Refresh), intents)
        }

    @Test
    fun `nothing cached and no connection offers a retry`() =
        runComposeUiTest {
            show(SpotsPreviewData.error)

            onNodeWithTag("myspots.error").assert(hasAnyDescendant(hasText("Couldn’t load your spots")))
            onNodeWithTag("myspots.retry").performClick()

            assertEquals(listOf<SpotsIntent>(SpotsIntent.Refresh), intents)
        }

    @Test
    fun `loading is announced and screen readers can refresh from the title`() =
        runComposeUiTest {
            show(SpotsPreviewData.loading)

            onNode(hasTestTag("myspots.loading") and hasContentDescription("Loading your spots")).assertExists()
            val refresh =
                onNode(isHeading() and hasText("Spots"))
                    .fetchSemanticsNode()
                    .config[androidx.compose.ui.semantics.SemanticsActions.CustomActions]
                    .single { it.label == "Refresh" }
            runOnIdle { refresh.action() }

            assertEquals(listOf<SpotsIntent>(SpotsIntent.Refresh), intents)
        }

    @Test
    fun `russian speakers get the tab in russian`() =
        runComposeUiTest {
            Locale.setDefault(Locale.forLanguageTag("ru"))
            show(SpotsPreviewData.ready)

            onNode(isHeading() and hasText("Споты")).assertIsDisplayed()
            scrollTo("myspots.card.nordstrand-bay")
            onNodeWithTag("myspots.drive.nordstrand-bay").assert(hasText("2 ч"))
            onNodeWithTag("myspots.tab.ALL").assert(hasText("Все споты"))
            onNodeWithTag("myspots.forecast.nordstrand-bay").assert(hasText("В прогнозе"))
            onNodeWithContentDescription("Ещё: Nordstrand Bay").assertExists()
            onNodeWithTag("myspots.add").assert(hasText("Добавить спот"))
            scrollTo("myspots.mapSource")
            onNodeWithTag("myspots.mapSource").assert(hasText("Карты: OpenFreeMap © OpenMapTiles.org, данные OpenStreetMap"))
        }

    @Test
    fun `no text is cut off at twice the font size on a phone`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(SpotsPreviewData.ready, fontScale = 2f)

            val checked = mutableSetOf<String>()
            val cutOff = mutableSetOf<String>()
            // The list only lays out what is on screen, so bring each card in before measuring its text.
            listOf("card.lake-weiss", "card.nordstrand-bay", "card.salt-lagoon", "mapSource").forEach { item ->
                scrollTo("myspots.$item")
                val fit = checkTexts()
                checked += fit.checked
                cutOff += fit.cutOff
            }

            assertTrue("Salt Lagoon" in checked, "The last card was never measured: $checked")
            assertTrue(checked.any { it.startsWith("Maps: ") }, "The credit was never measured: $checked")
            assertEquals(emptySet(), cutOff)
        }
}
