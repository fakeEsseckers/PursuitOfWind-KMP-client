package id.esseckers.pursuitofwind.app.navigation

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import id.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme
import id.esseckers.pursuitofwind.core.link.PlaceReading
import id.esseckers.pursuitofwind.core.link.readPlace
import id.esseckers.pursuitofwind.core.platform.LinkLauncher
import id.esseckers.pursuitofwind.core.platform.ShareLauncher
import id.esseckers.pursuitofwind.data.fake.ControllableClock
import id.esseckers.pursuitofwind.data.model.GeoPoint
import id.esseckers.pursuitofwind.data.repository.ProfileRepository
import id.esseckers.pursuitofwind.feature.spotdetail.SATURDAY
import id.esseckers.pursuitofwind.feature.spotdetail.alex
import id.esseckers.pursuitofwind.feature.spotdetail.at
import id.esseckers.pursuitofwind.testing.RecordingLinkLauncher
import id.esseckers.pursuitofwind.testing.RecordingShareLauncher
import id.esseckers.pursuitofwind.testing.addSpot
import id.esseckers.pursuitofwind.testing.releaseMainDispatcher
import id.esseckers.pursuitofwind.testing.testGraph
import id.esseckers.pursuitofwind.testing.useMainDispatcher
import id.esseckers.pursuitofwind.testing.value
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import org.koin.compose.KoinIsolatedContext
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The links the app hands to other apps, with the app's real screens on the real data layer. "Route": a press on a GO day
 * of Today, and on a spot's forecast, hands the system the link to that spot's place. The credit under a forecast hands it
 * the site of the forecast's source, and the one under the small maps the licence of their data. Each says so in a message
 * when nothing can open the link. The system's link opening is a [RecordingLinkLauncher].
 */
@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
class RouteNavigationTest {
    private val clock = ControllableClock(at(SATURDAY, 8))
    private val graph =
        testGraph(clock).also { graph ->
            // As in AppNavigationTest: the desktop test runtime has no main dispatcher.
            runBlocking {
                graph.koin
                    .get<ProfileRepository>()
                    .save(alex())
                    .value()
            }
            graph.addSpot()
        }
    private val viewModels = ViewModelStore()
    private val owner =
        object : ViewModelStoreOwner {
            override val viewModelStore = viewModels
        }
    private val systemLocale = Locale.getDefault()
    private val launcher = graph.koin.get<LinkLauncher>() as RecordingLinkLauncher
    private val sharing = graph.koin.get<ShareLauncher>() as RecordingShareLauncher

    @BeforeTest
    fun english() {
        useMainDispatcher(Dispatchers.Unconfined)
        Locale.setDefault(Locale.ENGLISH)
    }

    @AfterTest
    fun tearDown() {
        viewModels.clear()
        graph.close()
        releaseMainDispatcher()
        Locale.setDefault(systemLocale)
    }

    @Test
    fun `Route on a GO day opens the way to that spot, and a message says so when nothing can open it`() =
        runComposeUiTest {
            showApp()

            val route = "today.route.$SATURDAY"
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag(route)).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("today.days").performScrollToNode(hasTestTag(route))
            onNodeWithTag(route).performClick()

            waitUntil(timeoutMillis = TIMEOUT_MS) { launcher.opened.isNotEmpty() }
            assertEquals(listOf(NORDSTRAND_ROUTE), launcher.opened)
            // The card did not open the forecast, and nothing was said: the link was opened.
            onNodeWithTag("today.header").assertIsDisplayed()
            onNodeWithText("No app could open the route").assertDoesNotExist()

            launcher.result = false
            onNodeWithTag(route).performClick()

            waitUntil(timeoutMillis = TIMEOUT_MS) { launcher.opened.size == 2 }
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasText("No app could open the route")).fetchSemanticsNodes().isNotEmpty() }
            assertEquals(listOf(NORDSTRAND_ROUTE, NORDSTRAND_ROUTE), launcher.opened)
        }

    @Test
    fun `Route on a spot's forecast opens the way to that spot, and a message says so when nothing can open it`() =
        runComposeUiTest {
            showApp()
            val saturday = "today.day.$SATURDAY"
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag(saturday)).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("today.days").performScrollToNode(hasTestTag(saturday))
            // The card's own press, not a tap at its middle: "Route" stands on the card too.
            onNodeWithTag(saturday).performSemanticsAction(SemanticsActions.OnClick)
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("spot.route")).fetchSemanticsNodes().isNotEmpty() }

            onNodeWithTag("spot.route").assertIsDisplayed().performClick()
            assertEquals(listOf(NORDSTRAND_ROUTE), launcher.opened)
            onNodeWithText("No app could open the route").assertDoesNotExist()

            launcher.result = false
            onNodeWithTag("spot.route").performClick()

            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasText("No app could open the route")).fetchSemanticsNodes().isNotEmpty() }
            assertEquals(listOf(NORDSTRAND_ROUTE, NORDSTRAND_ROUTE), launcher.opened)
        }

    @Test
    fun `Share sends the session from Today, and the spot from its forecast and from the Spots tab`() =
        runComposeUiTest {
            showApp()
            val share = "today.share.$SATURDAY"
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag(share)).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("today.days").performScrollToNode(hasTestTag(share))
            onNodeWithTag(share).performClick()
            waitUntil(timeoutMillis = TIMEOUT_MS) { sharing.shared.size == 1 }
            // The card did not open the forecast.
            onNodeWithTag("today.header").assertIsDisplayed()

            onNodeWithTag("today.day.$SATURDAY").performSemanticsAction(SemanticsActions.OnClick)
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("spot.share")).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("spot.share").performClick()
            waitUntil(timeoutMillis = TIMEOUT_MS) { sharing.shared.size == 2 }

            onNodeWithContentDescription("Back").performClick()
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("tab.spots")).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("tab.spots").performClick()
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("myspots.share.spt_0001")).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("myspots.share.spt_0001").performClick()
            waitUntil(timeoutMillis = TIMEOUT_MS) { sharing.shared.size == 3 }

            val (session, forecast, card) = sharing.shared
            assertTrue(session.startsWith("Up for a session? Nordstrand Bay, "), session)
            assertEquals("Nordstrand Bay", forecast.lines().first())
            assertEquals(forecast, card)
            val place = PlaceReading.Found(GeoPoint(54.4936, 8.8131))
            assertEquals(listOf<PlaceReading>(place, place, place), sharing.shared.map(::readPlace))
        }

    @Test
    fun `the credit under a forecast opens the site of its source, on Today and on a spot, and a message says so when nothing can`() =
        runComposeUiTest {
            showApp()
            val saturday = "today.day.$SATURDAY"
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag(saturday)).fetchSemanticsNodes().isNotEmpty() }

            onNodeWithTag("today.days").performScrollToNode(hasTestTag("forecast.source"))
            onNodeWithTag("forecast.source").assertIsDisplayed().performClick()
            waitUntil(timeoutMillis = TIMEOUT_MS) { launcher.opened.isNotEmpty() }
            assertEquals(listOf(FORECAST_SOURCE), launcher.opened)
            onNodeWithText("No app could open the link").assertDoesNotExist()

            launcher.result = false
            onNodeWithTag("forecast.source").performClick()
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasText("No app could open the link")).fetchSemanticsNodes().isNotEmpty() }
            assertEquals(listOf(FORECAST_SOURCE, FORECAST_SOURCE), launcher.opened)

            launcher.result = true
            onNodeWithTag("today.days").performScrollToNode(hasTestTag(saturday))
            onNodeWithTag(saturday).performSemanticsAction(SemanticsActions.OnClick)
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("spot.ready")).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("forecast.source").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
            assertEquals(listOf(FORECAST_SOURCE, FORECAST_SOURCE, FORECAST_SOURCE), launcher.opened)
        }

    @Test
    fun `the credit under the small maps opens the licence of their data and a message says so when nothing can`() =
        runComposeUiTest {
            showApp()
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("tab.spots")).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("tab.spots").performClick()
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("myspots.share.spt_0001")).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("myspots.list").performScrollToNode(hasTestTag("myspots.mapSource"))

            onNodeWithTag("myspots.mapSource").performSemanticsAction(SemanticsActions.OnClick)
            waitUntil(timeoutMillis = TIMEOUT_MS) { launcher.opened.isNotEmpty() }
            onNodeWithText("No app could open the link").assertDoesNotExist()

            launcher.result = false
            onNodeWithTag("myspots.mapSource").performSemanticsAction(SemanticsActions.OnClick)
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasText("No app could open the link")).fetchSemanticsNodes().isNotEmpty() }
            assertEquals(List(2) { "https://www.openstreetmap.org/copyright" }, launcher.opened)
        }

    /** The app on the test graph, at Today. */
    private fun ComposeUiTest.showApp() {
        setContent {
            KoinIsolatedContext(graph) {
                CompositionLocalProvider(LocalViewModelStoreOwner provides owner) { PursuitOfWindTheme { AppNavigation() } }
            }
        }
    }

    private companion object {
        /** Room, DataStore and the HTTP engine run on real threads here; leave room for a cold JVM on CI. */
        const val TIMEOUT_MS = 10_000L

        /** The route to Nordstrand Bay: its coordinates and nothing else. */
        const val NORDSTRAND_ROUTE = "https://www.google.com/maps/dir/?api=1&destination=54.4936%2C8.8131"

        /** Where the credit under a forecast leads. */
        const val FORECAST_SOURCE = "https://open-meteo.com/"
    }
}
