package id.esseckers.pursuitofwind.app.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import id.esseckers.pursuitofwind.app.language.AppLocale
import id.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme
import id.esseckers.pursuitofwind.core.designsystem.theme.Spacing
import id.esseckers.pursuitofwind.core.map.SpotMap
import id.esseckers.pursuitofwind.data.fake.ControllableClock
import id.esseckers.pursuitofwind.data.model.AppLanguage
import id.esseckers.pursuitofwind.data.model.GeoPoint
import id.esseckers.pursuitofwind.data.repository.ProfileRepository
import id.esseckers.pursuitofwind.data.repository.SpotRepository
import id.esseckers.pursuitofwind.feature.spotdetail.NORDSTRAND
import id.esseckers.pursuitofwind.feature.spotdetail.SATURDAY
import id.esseckers.pursuitofwind.feature.spotdetail.SUNDAY
import id.esseckers.pursuitofwind.feature.spotdetail.alex
import id.esseckers.pursuitofwind.feature.spotdetail.at
import id.esseckers.pursuitofwind.testing.RecordingAppLocale
import id.esseckers.pursuitofwind.testing.ScriptedSpotMap
import id.esseckers.pursuitofwind.testing.addSpot
import id.esseckers.pursuitofwind.testing.addSpotOnMap
import id.esseckers.pursuitofwind.testing.releaseMainDispatcher
import id.esseckers.pursuitofwind.testing.testGraph
import id.esseckers.pursuitofwind.testing.useMainDispatcher
import id.esseckers.pursuitofwind.testing.value
import id.esseckers.pursuitofwind.testing.waitForTag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.koin.compose.KoinIsolatedContext
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours

/**
 * The app's navigation with its real screens on the real data layer: Today opens a spot's forecast at the tapped day,
 * and back returns to Today.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
class AppNavigationTest {
    private val clock = ControllableClock(at(SATURDAY, 8))
    private val lazyGraph =
        lazy {
            testGraph(clock).also { graph ->
                // The desktop test runtime has no main dispatcher. Unconfined runs ViewModel work on the thread that
                // resumes it, and counts every thread as the main one, which is what lifecycle checks when the
                // navigation moves entries. It gives up the app's one-main-thread guarantee, which is fine for one
                // user flow but not for racing intents.
                runBlocking {
                    graph.koin
                        .get<ProfileRepository>()
                        .save(alex())
                        .value()
                }
                graph.addSpot()
            }
        }
    private val graph by lazyGraph
    private val viewModels = ViewModelStore()
    private val owner =
        object : ViewModelStoreOwner {
            override val viewModelStore = viewModels
        }
    private val systemLocale = Locale.getDefault()

    @BeforeTest
    fun english() {
        useMainDispatcher(Dispatchers.Unconfined)
        Locale.setDefault(Locale.ENGLISH)
    }

    @AfterTest
    fun tearDown() {
        viewModels.clear()
        if (lazyGraph.isInitialized()) graph.close()
        releaseMainDispatcher()
        Locale.setDefault(systemLocale)
    }

    @Test
    fun `a day on Today opens the forecast of its spot and back returns`() =
        runComposeUiTest {
            setContent {
                KoinIsolatedContext(graph) {
                    CompositionLocalProvider(LocalViewModelStoreOwner provides owner) { PursuitOfWindTheme { AppNavigation() } }
                }
            }

            val saturday = "today.day.$SATURDAY"
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag(saturday)).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("today.days").performScrollToNode(hasTestTag(saturday))
            onNodeWithTag(saturday).performClick()

            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("spot.ready")).fetchSemanticsNodes().isNotEmpty() }
            onNode(isHeading() and hasText("Nordstrand Bay")).assertIsDisplayed()
            // Opened at the day that was tapped, the only day on the screen.
            onNodeWithTag("spot.day").assert(hasText("Today"))
            onNodeWithTag("spot.details").assertIsDisplayed()

            onNodeWithContentDescription("Back").performClick()
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("today.header")).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("today.header").assertIsDisplayed()
        }

    @Test
    fun `the card of tomorrow on Today opens the forecast of tomorrow`() =
        runComposeUiTest {
            showApp()

            val sunday = "today.day.$SUNDAY"
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag(sunday)).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("today.days").performScrollToNode(hasTestTag(sunday))
            onNodeWithTag(sunday).performClick()

            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("spot.ready")).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("spot.day").assert(hasText("Tomorrow"))
            onNodeWithTag("spot.hour.0").assert(hasContentDescription("Tomorrow 00:00:", substring = true))
        }

    @Test
    fun `the map preview opens the map on the spot, chosen, and back returns to the forecast`() =
        runComposeUiTest {
            showApp()
            val saturday = "today.day.$SATURDAY"
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag(saturday)).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("today.days").performScrollToNode(hasTestTag(saturday))
            onNodeWithTag(saturday).performClick()
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("spot.ready")).fetchSemanticsNodes().isNotEmpty() }

            onNodeWithTag("spot.map").performClick()

            val map = graph.koin.get<SpotMap>() as ScriptedSpotMap
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("spotmap.bottom")).fetchSemanticsNodes().isNotEmpty() }
            waitUntil(timeoutMillis = TIMEOUT_MS) { runOnIdle { map.shown?.markers?.any { it.selected } == true } }
            assertEquals(
                listOf(NORDSTRAND),
                runOnIdle {
                    map.shown
                        ?.markers
                        .orEmpty()
                        .filter { it.selected }
                        .map { it.id }
                },
            )
            onNodeWithContentDescription("Back").performClick()
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("spot.ready")).fetchSemanticsNodes().isNotEmpty() }
            onNode(isHeading() and hasText("Nordstrand Bay")).assertIsDisplayed()
        }

    @Test
    fun `the Profile tab shows the saved profile and the Today tab comes back`() =
        runComposeUiTest {
            setContent {
                KoinIsolatedContext(graph) {
                    CompositionLocalProvider(LocalViewModelStoreOwner provides owner) { PursuitOfWindTheme { AppNavigation() } }
                }
            }

            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("today.header")).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("tab.today").assertIsSelected()
            onNodeWithTag("tab.profile").performClick()

            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("profile.form")).fetchSemanticsNodes().isNotEmpty() }
            onNode(isHeading() and hasText("Profile")).assertIsDisplayed()
            onNodeWithTag("profile.weight").assert(hasText("80"))
            onNodeWithTag("tab.profile").assertIsSelected()

            onNodeWithTag("tab.today").performClick()
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("today.header")).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("tab.today").assertIsSelected()
        }

    @Test
    fun `a rider without a spot adds one from Today and gets an answer`() =
        runComposeUiTest {
            // Its last spot went on another device: this one starts at Today with what it cached and finds out there.
            runBlocking {
                graph.koin
                    .get<SpotRepository>()
                    .remove(NORDSTRAND)
                    .value()
            }
            setContent {
                KoinIsolatedContext(graph) {
                    CompositionLocalProvider(
                        LocalViewModelStoreOwner provides owner,
                    ) { PursuitOfWindTheme { AppNavigation(start = Destination.Today, language = AppLanguage.SYSTEM) } }
                }
            }

            waitForTag("today.addSpot")
            onNodeWithTag("today.addSpot").performClick()
            addSpotOnMap(graph)

            val saturday = "today.day.$SATURDAY"
            waitForTag(saturday)
            onNodeWithTag("tab.today").assertIsSelected()
        }

    @Test
    fun `a language picked in the profile switches the whole app and keeps the screen and the draft`() =
        runComposeUiTest {
            setContent {
                KoinIsolatedContext(graph) {
                    CompositionLocalProvider(LocalViewModelStoreOwner provides owner) { PursuitOfWindTheme { AppNavigation() } }
                }
            }

            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("today.header")).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("tab.profile").performClick()
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("profile.form")).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("profile.weight").performTextClearance()
            onNodeWithTag("profile.weight").performTextInput("78")
            onNodeWithTag("profile.language.RUSSIAN").performScrollTo().performClick()

            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(isHeading() and hasText("Профиль")).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("tab.profile").assertIsSelected()
            onNodeWithTag("tab.today").assert(hasText("Сегодня"))
            onNodeWithTag("profile.weight").assert(hasText("78"))
            // The phone's language first, then the one picked.
            assertEquals(listOf(null, "ru"), (graph.koin.get<AppLocale>() as RecordingAppLocale).tags)
        }

    @Test
    fun `on a phone a spot added from the Spots tab leads to Today and shows on the tab`() =
        runSkikoComposeUiTest(size = Size(PHONE_WIDTH, PHONE_HEIGHT)) {
            showApp()
            waitForTag("today.header")
            onNodeWithTag("tab.spots").performClick()
            waitForTag("myspots.card.spt_0001")
            onNodeWithTag("myspots.add").performClick()
            addSpotOnMap(graph, name = "Sand Spit")

            // The answer first: that is what the spot was added for.
            waitForTag("today.header")
            onNodeWithTag("tab.today").assertIsSelected()
            onNodeWithTag("tab.spots").performClick()
            waitForTag("myspots.list")
            openFromList("spt_0002")
            waitUntil(timeoutMillis = TIMEOUT_MS) { forecastOf("Sand Spit") }
            waitForTag("spot.ready")
            onNodeWithContentDescription("Back").performClick()
            waitForTag("myspots.list")
            onNodeWithTag("tab.spots").assertIsSelected()
        }

    @Test
    fun `on a phone a removed spot comes back with Undo and stays after a refresh`() =
        runSkikoComposeUiTest(size = Size(PHONE_WIDTH, PHONE_HEIGHT)) {
            showApp()
            waitForTag("today.header")
            onNodeWithTag("tab.spots").performClick()
            waitForTag("myspots.menu.spt_0001")
            deleteFromList("spt_0001")

            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasText("Undo")).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("myspots.card.spt_0001").assertDoesNotExist()
            onNodeWithText("Undo").performClick()

            // The spot added in its place is as it was, under an id of its own.
            waitForTag("myspots.open.spt_0002")
            val refresh =
                onNode(isHeading() and hasText("Spots"))
                    .fetchSemanticsNode()
                    .config[SemanticsActions.CustomActions]
                    .single { it.label == "Refresh" }
            runOnIdle { refresh.action() }
            waitForIdle()
            val left =
                runBlocking {
                    graph.koin
                        .get<SpotRepository>()
                        .spots
                        .first()
                        .value
                        .map { it.name to it.drive }
                }
            assertEquals(listOf("Nordstrand Bay" to 2.hours), left)
            onNodeWithTag("myspots.card.spt_0001").assertDoesNotExist()
        }

    @Test
    fun `with every spot out of the forecast Today leads to the Spots tab`() =
        runSkikoComposeUiTest(size = Size(PHONE_WIDTH, PHONE_HEIGHT)) {
            runBlocking {
                graph.koin
                    .get<SpotRepository>()
                    .setInForecast(NORDSTRAND, inForecast = false)
                    .value()
            }
            showApp()

            waitForTag("today.chooseSpots")
            onNodeWithTag("today.chooseSpots").performClick()

            // Straight to the list with the switch in it, and not to the same message again.
            waitForTag("myspots.forecast.${NORDSTRAND.value}")
            onNodeWithTag("tab.spots").assertIsSelected()
            onNodeWithTag("myspots.tab.ALL").assertIsSelected()
        }

    @Test
    fun `on a phone a spot is changed on the map from its menu on the Spots tab`() =
        runSkikoComposeUiTest(size = Size(PHONE_WIDTH, PHONE_HEIGHT)) {
            val mine = NORDSTRAND.value
            showApp()
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("today.header")).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("tab.spots").performClick()
            waitForTag("myspots.list")
            val menu = "myspots.menu.$mine"
            waitForTag(menu)
            onNodeWithTag("myspots.list").performScrollToNode(hasTestTag(menu))
            onNodeWithTag(menu).performClick()
            onNodeWithTag("myspots.change.$mine").performClick()

            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("spotmap.name")).fetchSemanticsNodes().isNotEmpty() }
            onNode(isHeading() and hasText("Change the spot")).assertIsDisplayed()
            onNodeWithTag("spotmap.name").performScrollTo().performTextClearance()
            onNodeWithTag("spotmap.name").performTextInput("North Spit")
            onNodeWithTag("spotmap.save").performScrollTo().performClick()

            waitUntil(timeoutMillis = TIMEOUT_MS) {
                onAllNodes(hasTestTag("myspots.card.$mine") and hasAnyDescendant(hasText("North Spit"))).fetchSemanticsNodes().isNotEmpty()
            }
            onNodeWithTag("tab.spots").assertIsSelected()
        }

    @Test
    fun `on a phone the small map on a spot's card opens the spot`() =
        runSkikoComposeUiTest(size = Size(PHONE_WIDTH, PHONE_HEIGHT)) {
            showApp()
            waitForTag("today.header")
            onNodeWithTag("tab.spots").performClick()
            val card = "myspots.map.${NORDSTRAND.value}"
            waitForTag(card)
            onNodeWithTag(card).performClick()

            waitForTag("spot.map")
            onNode(isHeading() and hasText("Nordstrand Bay")).assertIsDisplayed()
        }

    @Test
    fun `system back on the map goes back step by step and then leaves it`() =
        runSkikoComposeUiTest(size = Size(PHONE_WIDTH, PHONE_HEIGHT)) {
            val back = SystemBack()
            showApp(back)
            waitForTag("today.header")
            onNodeWithTag("tab.spots").performClick()
            waitForTag("myspots.add")
            onNodeWithTag("myspots.add").performClick()
            waitForTag("map")
            val map = graph.koin.get<SpotMap>() as ScriptedSpotMap
            runOnIdle { map.lookAt(GeoPoint(54.40, 8.60)) }
            onNodeWithTag("spotmap.here").performScrollTo().performClick()
            runOnIdle { map.tap(GeoPoint(54.40, 8.597)) }
            onNodeWithTag("spotmap.next").performScrollTo().performClick()
            onNodeWithTag("spotmap.name").assertExists()

            runOnIdle { back.input.backCompleted() }
            onNodeWithTag("spotmap.water").assertExists()
            // The bar's button does the same.
            onNodeWithContentDescription("Back").performClick()
            onNodeWithTag("spotmap.here").assertExists()
            runOnIdle { back.input.backCompleted() }

            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("map")).fetchSemanticsNodes().isEmpty() }
            onNodeWithTag("tab.spots").assertIsSelected()
        }

    @Test
    fun `on a phone the tabs are a bar along the bottom`() =
        runSkikoComposeUiTest(size = Size(PHONE_WIDTH, PHONE_HEIGHT)) {
            showApp()
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("today.header")).fetchSemanticsNodes().isNotEmpty() }

            val today = onNodeWithTag("tab.today").getUnclippedBoundsInRoot()
            val profile = onNodeWithTag("tab.profile").getUnclippedBoundsInRoot()
            assertEquals(today.top, profile.top)
            assertTrue(profile.left >= today.right, "$today $profile")
            assertTrue(today.top > (PHONE_HEIGHT / 2).dp, today.toString())
        }

    @Test
    fun `a tab keeps its layout wherever it is placed as during a slide`() =
        runSkikoComposeUiTest(size = Size(PHONE_WIDTH, PHONE_HEIGHT)) {
            // A slide moves the tab sideways a little every frame. What the tab keeps clear of must not follow its
            // position, or its content would squeeze and reflow on every frame of the slide.
            setContent {
                Box(modifier = Modifier.offset(x = (-SLIDE).dp)) {
                    KoinIsolatedContext(graph) {
                        CompositionLocalProvider(LocalViewModelStoreOwner provides owner) { PursuitOfWindTheme { AppNavigation() } }
                    }
                }
            }
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("today.header")).fetchSemanticsNodes().isNotEmpty() }

            // The header's own margins, and nothing for where it is.
            val header = onNodeWithTag("today.header").getUnclippedBoundsInRoot()
            assertEquals(Spacing.m - SLIDE.dp, header.left)
            assertEquals(PHONE_WIDTH.dp - Spacing.m * 2, header.right - header.left)
        }

    @Test
    fun `on a tablet the tabs are a rail along the start`() =
        runSkikoComposeUiTest(size = Size(TABLET_WIDTH, TABLET_HEIGHT)) {
            showApp()
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("today.header")).fetchSemanticsNodes().isNotEmpty() }

            val today = onNodeWithTag("tab.today").getUnclippedBoundsInRoot()
            val profile = onNodeWithTag("tab.profile").getUnclippedBoundsInRoot()
            assertEquals(today.left, profile.left)
            assertTrue(profile.top >= today.bottom, "$today $profile")
            assertTrue(today.right < (TABLET_WIDTH / 2).dp, today.toString())
            // The tab lays out beside the rail.
            assertTrue(onNodeWithTag("today.header").getUnclippedBoundsInRoot().left >= today.right)
        }

    @Test
    fun `on a tablet a spot opened from Spots shows beside the list and the next one takes its place`() =
        runSkikoComposeUiTest(size = Size(TABLET_WIDTH, TABLET_HEIGHT)) {
            val lakeWeiss = graph.addSpot("Lake Weiss", drive = 1.hours, location = GeoPoint(52.4123, 11.6274))
            showApp()
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("today.header")).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("tab.spots").performClick()
            waitForTag("myspots.list")
            // Until a spot is opened, the pane beside the list says where its forecast will show.
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("myspots.noSpot")).fetchSemanticsNodes().isNotEmpty() }

            openFromList("spt_0001")
            waitUntil(timeoutMillis = TIMEOUT_MS) { forecastOf("Nordstrand Bay") }
            onNodeWithTag("myspots.list").assertIsDisplayed()
            onNodeWithTag("myspots.noSpot").assertDoesNotExist()
            val list = onNodeWithTag("myspots.list").getUnclippedBoundsInRoot()
            assertTrue(list.right <= onNodeWithTag("spot.ready").getUnclippedBoundsInRoot().left)

            openFromList(lakeWeiss.id.value)
            waitUntil(timeoutMillis = TIMEOUT_MS) { forecastOf("Lake Weiss") && !forecastOf("Nordstrand Bay") }

            // The second forecast took the first one's place, so back returns to the list.
            onNodeWithContentDescription("Back").performClick()
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("myspots.noSpot")).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("spot.ready").assertDoesNotExist()
            onNodeWithTag("tab.spots").assertIsSelected()
        }

    @Test
    fun `on a tablet a spot removed from the list takes its forecast beside the list with it`() =
        runSkikoComposeUiTest(size = Size(TABLET_WIDTH, TABLET_HEIGHT)) {
            showApp()
            waitForTag("today.header")
            onNodeWithTag("tab.spots").performClick()
            openFromList("spt_0001")
            waitUntil(timeoutMillis = TIMEOUT_MS) { forecastOf("Nordstrand Bay") }

            deleteFromList("spt_0001")

            // The pane is as before a spot was opened, not a "Spot not found" that Undo would not mend.
            waitForTag("myspots.noSpot")
            assertFalse(forecastOf("Nordstrand Bay"))
            onNodeWithTag("tab.spots").assertIsSelected()
        }

    @Test
    fun `a screen opened from a tab hides the tabs`() =
        runComposeUiTest {
            setContent {
                KoinIsolatedContext(graph) {
                    CompositionLocalProvider(LocalViewModelStoreOwner provides owner) { PursuitOfWindTheme { AppNavigation() } }
                }
            }

            val saturday = "today.day.$SATURDAY"
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag(saturday)).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("tab.today").assertIsDisplayed()
            onNodeWithTag("today.days").performScrollToNode(hasTestTag(saturday))
            onNodeWithTag(saturday).performClick()

            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("spot.ready")).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("tab.today").assertDoesNotExist()
        }

    @Test
    fun `on a tablet system back closes the forecast beside the list and then returns from the tab to Today`() =
        runSkikoComposeUiTest(size = Size(TABLET_WIDTH, TABLET_HEIGHT)) {
            val back = SystemBack()
            showApp(back)

            openNordstrandFromSpots()
            onNodeWithTag("myspots.list").assertIsDisplayed()
            runOnIdle { back.input.backCompleted() }
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("spot.ready")).fetchSemanticsNodes().isEmpty() }
            onNodeWithTag("myspots.list").assertIsDisplayed()

            runOnIdle { back.input.backCompleted() }
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("myspots.list")).fetchSemanticsNodes().isEmpty() }
            onNodeWithTag("today.header").assertIsDisplayed()
        }

    @Test
    fun `on a phone a predictive back from a spot's forecast previews the Spots tab with its tabs`() =
        runSkikoComposeUiTest(size = Size(PHONE_WIDTH, PHONE_HEIGHT)) {
            val back = SystemBack()
            showApp(back)
            openNordstrandFromSpots()
            // One screen at a time on a phone: the forecast covers the list.
            onNodeWithTag("myspots.list").assertDoesNotExist()

            runOnIdle {
                back.input.backStarted(NavigationEvent(progress = 0f))
                back.input.backProgressed(NavigationEvent(progress = 0.5f))
            }
            waitForIdle()
            // Halfway through the gesture both screens show, and the tab below already has its tabs.
            assertTrue(onAllNodes(hasTestTag("spot.ready")).fetchSemanticsNodes().isNotEmpty())
            assertTrue(onAllNodes(hasTestTag("myspots.list")).fetchSemanticsNodes().isNotEmpty())
            assertTrue(onAllNodes(hasTestTag("tab.spots")).fetchSemanticsNodes().isNotEmpty())

            runOnIdle { back.input.backCompleted() }
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("spot.ready")).fetchSemanticsNodes().isEmpty() }
            onNodeWithTag("myspots.list").assertIsDisplayed()
        }

    @Test
    fun `on a phone the screens on the back stack come back after the app's state is restored`() =
        runSkikoComposeUiTest(size = Size(PHONE_WIDTH, PHONE_HEIGHT)) {
            restoreWithNordstrandOpen()

            onNodeWithTag("myspots.list").assertDoesNotExist()
            onNodeWithContentDescription("Back").performClick()
            waitForTag("myspots.list")
            onNodeWithTag("tab.spots").assertIsSelected()
        }

    @Test
    fun `on a tablet a forecast opened from the list comes back beside it after the app's state is restored`() =
        runSkikoComposeUiTest(size = Size(TABLET_WIDTH, TABLET_HEIGHT)) {
            restoreWithNordstrandOpen()

            // The key still says it was opened from the list, so it shows beside it again.
            waitForTag("myspots.list")
            val list = onNodeWithTag("myspots.list").getUnclippedBoundsInRoot()
            assertTrue(list.right <= onNodeWithTag("spot.ready").getUnclippedBoundsInRoot().left)
        }

    @Test
    fun `on a tablet a forecast opened from Today is a screen of its own`() =
        runSkikoComposeUiTest(size = Size(TABLET_WIDTH, TABLET_HEIGHT)) {
            showApp()
            val saturday = "today.day.$SATURDAY"
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag(saturday)).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag(saturday).performClick()

            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("spot.ready")).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("tab.today").assertDoesNotExist()
            val forecast = onNodeWithTag("spot.ready").getUnclippedBoundsInRoot()
            assertTrue(forecast.left < (TABLET_WIDTH / 4).dp && forecast.right > (TABLET_WIDTH * 3 / 4).dp, forecast.toString())
        }

    @Test
    fun `on a phone in landscape the tabs are a bar and a spot's forecast covers the list`() =
        runSkikoComposeUiTest(size = Size(LANDSCAPE_PHONE_WIDTH, LANDSCAPE_PHONE_HEIGHT)) {
            showApp()
            openNordstrandFromSpots()

            // Wide enough for two panes, but short: the tabs are a bar, and one screen shows at a time.
            onNodeWithTag("myspots.list").assertDoesNotExist()
            onNodeWithContentDescription("Back").performClick()
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("myspots.list")).fetchSemanticsNodes().isNotEmpty() }
            val today = onNodeWithTag("tab.today").getUnclippedBoundsInRoot()
            assertEquals(today.top, onNodeWithTag("tab.profile").getUnclippedBoundsInRoot().top)
        }

    /** Deletes [spotId] from its card's menu and confirms it. */
    private fun ComposeUiTest.deleteFromList(spotId: String) {
        onNodeWithTag("myspots.list").performScrollToNode(hasTestTag("myspots.menu.$spotId"))
        onNodeWithTag("myspots.menu.$spotId").performClick()
        onNodeWithTag("myspots.remove.$spotId").performClick()
        waitForTag("myspots.removeDialog.confirm")
        onNodeWithTag("myspots.removeDialog.confirm").performClick()
    }

    /** Opens the forecast of [spotId] from the Spots list. */
    private fun ComposeUiTest.openFromList(spotId: String) {
        val open = "myspots.open.$spotId"
        waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag(open)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("myspots.list").performScrollToNode(hasTestTag(open))
        onNodeWithTag(open).performClick()
    }

    /** True while a forecast of the spot named [name] is on screen. */
    private fun ComposeUiTest.forecastOf(name: String): Boolean =
        onAllNodes(hasAnyAncestor(hasTestTag("spot.header")) and hasText(name, substring = true)).fetchSemanticsNodes().isNotEmpty()

    /** The app on the test graph; [systemBack], when given, is where system back comes from. */
    private fun ComposeUiTest.showApp(systemBack: SystemBack? = null) {
        setContent {
            KoinIsolatedContext(graph) {
                CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
                    if (systemBack == null) {
                        PursuitOfWindTheme { AppNavigation() }
                    } else {
                        CompositionLocalProvider(
                            LocalNavigationEventDispatcherOwner provides systemBack,
                        ) { PursuitOfWindTheme { AppNavigation() } }
                    }
                }
            }
        }
    }

    /**
     * Opens Nordstrand Bay's forecast from the Spots tab, then restores the app's saved state as after process death.
     * `StateRestorationTester` does not run on desktop, so this saves the registry, disposes the app with its ViewModels
     * and composes it again. The registry takes any value, so this checks the back stack's round trip through its
     * serializers, not what fits in a Bundle; the Koin graph and its data stay, as the database and DataStore would.
     */
    private fun ComposeUiTest.restoreWithNordstrandOpen() {
        var registry by mutableStateOf(SaveableStateRegistry(restoredValues = null) { true })
        var shown by mutableStateOf(true)
        setContent {
            if (shown) {
                CompositionLocalProvider(LocalSaveableStateRegistry provides registry) {
                    KoinIsolatedContext(graph) {
                        CompositionLocalProvider(LocalViewModelStoreOwner provides owner) { PursuitOfWindTheme { AppNavigation() } }
                    }
                }
            }
        }

        openNordstrandFromSpots()
        val saved = runOnIdle { registry.performSave() }
        shown = false
        waitForIdle()
        runOnIdle { viewModels.clear() }
        registry = SaveableStateRegistry(restoredValues = saved) { true }
        shown = true
        waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("spot.ready")).fetchSemanticsNodes().isNotEmpty() }
    }

    /** From Today to the Spots tab, then Nordstrand Bay's forecast. */
    private fun ComposeUiTest.openNordstrandFromSpots() {
        waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("today.header")).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("tab.spots").performClick()
        waitForTag("myspots.list")
        val open = "myspots.open.spt_0001"
        waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag(open)).fetchSemanticsNodes().isNotEmpty() }
        onNodeWithTag("myspots.list").performScrollToNode(hasTestTag(open))
        onNodeWithTag(open).performClick()
        waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag("spot.ready")).fetchSemanticsNodes().isNotEmpty() }
    }

    /** System back as Android and iOS send it: through the navigation event dispatcher, not a screen's back button. */
    private class SystemBack : NavigationEventDispatcherOwner {
        val input = DirectNavigationEventInput()
        override val navigationEventDispatcher = NavigationEventDispatcher().apply { addInput(input) }
    }

    private companion object {
        /** Room, DataStore and the HTTP engine run on real threads here; leave room for a cold JVM on CI. */
        const val TIMEOUT_MS = 10_000L

        /** How far a tab is moved in the slide test, in dp. */
        const val SLIDE = 100f

        /** Window sizes in dp (the test density is 1): a compact width, and an expanded one. */
        const val PHONE_WIDTH = 400f
        const val PHONE_HEIGHT = 800f
        const val TABLET_WIDTH = 1280f
        const val TABLET_HEIGHT = 800f

        /** Wide enough for two panes, but short: a phone in landscape. */
        const val LANDSCAPE_PHONE_WIDTH = 900f
        const val LANDSCAPE_PHONE_HEIGHT = 400f
    }
}
