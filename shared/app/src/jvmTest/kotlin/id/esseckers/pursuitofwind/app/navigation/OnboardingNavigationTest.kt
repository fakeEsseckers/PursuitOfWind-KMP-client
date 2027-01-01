package id.esseckers.pursuitofwind.app.navigation

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.LocalSaveableStateRegistry
import androidx.compose.runtime.saveable.SaveableStateRegistry
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import id.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme
import id.esseckers.pursuitofwind.core.link.AppLink
import id.esseckers.pursuitofwind.core.platform.LinkLauncher
import id.esseckers.pursuitofwind.data.fake.ControllableClock
import id.esseckers.pursuitofwind.data.repository.ProfileRepository
import id.esseckers.pursuitofwind.data.repository.SpotRepository
import id.esseckers.pursuitofwind.feature.spotdetail.NORDSTRAND
import id.esseckers.pursuitofwind.feature.spotdetail.SATURDAY
import id.esseckers.pursuitofwind.feature.spotdetail.alex
import id.esseckers.pursuitofwind.feature.spotdetail.at
import id.esseckers.pursuitofwind.testing.RecordingLinkLauncher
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
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/**
 * A new rider's first launch on the real screens and data layer: Welcome, the profile, the first spot, and Today with an
 * answer, the whole way through the in-app fake backend.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
class OnboardingNavigationTest {
    private val clock = ControllableClock(at(SATURDAY, 8))
    private val lazyGraph = lazy { testGraph(clock) }
    private val graph by lazyGraph
    private val viewModels = ViewModelStore()
    private val owner =
        object : ViewModelStoreOwner {
            override val viewModelStore = viewModels
        }
    private val systemLocale = Locale.getDefault()

    @BeforeTest
    fun setUp() {
        // See AppNavigationTest: the desktop test runtime has no main dispatcher.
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

    private fun ComposeUiTest.showApp() {
        setContent {
            KoinIsolatedContext(graph) {
                CompositionLocalProvider(LocalViewModelStoreOwner provides owner) { PursuitOfWindTheme { AppNavigation() } }
            }
        }
    }

    /** From Welcome through the form with a weight in it, the least a profile needs. */
    private fun ComposeUiTest.setUpProfile() {
        waitForTag("welcome")
        onNodeWithTag("welcome.start").performScrollTo().performClick()
        waitForTag("profile.form")
        onNodeWithTag("profile.weight").performTextInput("70")
        onNodeWithTag("profile.save").performClick()
    }

    @Test
    fun `a new rider goes from welcome through the profile and the first spot to an answer on Today`() =
        runComposeUiTest {
            showApp()
            waitForTag("welcome")
            onNodeWithTag("tab.today").assertDoesNotExist()

            setUpProfile()

            // Straight to the map: the first spot is added there, and nothing else leads on.
            waitForTag("map")
            onNode(isHeading() and hasText("New spot")).assertIsDisplayed()
            onNodeWithTag("spotmap.save").assertDoesNotExist()
            addSpotOnMap(graph, name = "Sand Spit")

            waitForTag("today.day.$SATURDAY")
            onNodeWithTag("today.header").assertIsDisplayed()
            onNodeWithTag("tab.today").assertIsSelected()

            runBlocking {
                assertEquals(
                    70.0,
                    graph.koin
                        .get<ProfileRepository>()
                        .profile
                        .first()
                        .value
                        ?.own
                        ?.weightKg,
                )
                val added =
                    graph.koin
                        .get<SpotRepository>()
                        .spots
                        .first()
                        .value
                        .single()
                assertEquals("Sand Spit" to 60.minutes, added.name to added.drive)
            }
        }

    @Test
    fun `the privacy policy opens from Welcome and a message says so when nothing can`() =
        runComposeUiTest {
            val launcher = graph.koin.get<LinkLauncher>() as RecordingLinkLauncher
            showApp()
            waitForTag("welcome")

            onNodeWithTag("welcome.privacy").performScrollTo().performClick()
            assertEquals(listOf(PRIVACY_POLICY), launcher.opened)
            onNodeWithTag("welcome").assertIsDisplayed()

            launcher.result = false
            onNodeWithTag("welcome.privacy").performClick()
            waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasText("No app could open the link")).fetchSemanticsNodes().isNotEmpty() }
            onNodeWithTag("welcome").assertIsDisplayed()
        }

    @Test
    fun `a link to a spot opened by a new rider waits through onboarding and then opens the forecast`() =
        runComposeUiTest {
            showApp()
            waitForTag("welcome")

            // The spot the rider is about to add: the first one of the server.
            assertTrue(graph.koin.get<PendingLinks>().open("pursuitofwind://spot/${NORDSTRAND.value}"))
            // Nothing moves: there is no forecast to judge for a rider without a profile.
            onNodeWithTag("welcome").assertIsDisplayed()
            setUpProfile()
            addSpotOnMap(graph, name = "Sand Spit")

            waitForTag("spot.ready")
            onNode(isHeading() and hasText("Sand Spit")).assertIsDisplayed()
        }

    @Test
    fun `a link that waits through onboarding comes back with the screens after the app's state is restored`() =
        runComposeUiTest {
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
            waitForTag("welcome")
            val links = graph.koin.get<PendingLinks>()
            assertTrue(links.open("pursuitofwind://spot/spt_0001"))
            onNodeWithTag("welcome.start").performScrollTo().performClick()
            waitForTag("profile.form")

            // The system ends the process while the rider is away: what was in memory is gone, the saved state is not.
            val saved = runOnIdle { registry.performSave() }
            shown = false
            waitForIdle()
            runOnIdle { viewModels.clear() }
            links.opened(AppLink.Spot("spt_0001"))
            registry = SaveableStateRegistry(restoredValues = saved) { true }
            shown = true

            waitForTag("profile.form")
            waitUntil(timeoutMillis = TIMEOUT_MS) { links.link.value == AppLink.Spot("spt_0001") }
        }

    @Test
    fun `a rider whose spots came back with the account goes on without adding one again`() =
        runComposeUiTest {
            // The same phone after a reinstall: the server still has the rider's spot, the app has no profile yet.
            graph.addSpot()
            showApp()

            setUpProfile()

            waitForTag("today.header")
            onNodeWithTag("tab.today").assertIsSelected()
        }

    @Test
    fun `back from the first spot returns to the profile with what was saved`() =
        runComposeUiTest {
            showApp()
            setUpProfile()
            waitForTag("map")

            onNodeWithContentDescription("Back").performClick()

            waitForTag("profile.form")
            onNodeWithTag("profile.weight").assert(hasText("70"))
        }

    @Test
    fun `a rider who left before adding a spot starts at the map and goes on to Today`() =
        runComposeUiTest {
            runBlocking {
                graph.koin
                    .get<ProfileRepository>()
                    .save(alex())
                    .value()
                graph.koin
                    .get<SpotRepository>()
                    .refresh()
                    .value()
            }
            showApp()

            waitForTag("map")
            onNodeWithTag("today.header").assertDoesNotExist()
            addSpotOnMap(graph)

            waitForTag("today.header")
            onNodeWithTag("tab.today").assertIsSelected()
        }

    @Test
    fun `a rider with a profile whose spots were never fetched starts at Today which finds them`() =
        runComposeUiTest {
            runBlocking {
                graph.koin
                    .get<ProfileRepository>()
                    .save(alex())
                    .value()
            }
            showApp()

            waitForTag("today.addSpot")
            onNodeWithTag("map").assertDoesNotExist()
        }

    private companion object {
        /** Room, DataStore and the HTTP engine run on real threads here; leave room for a cold JVM on CI. */
        const val TIMEOUT_MS = 10_000L

        const val PRIVACY_POLICY = "https://github.com/fakeEsseckers/PursuitOfWind-KMP-client/blob/main/docs/privacy-policy.md"
    }
}
