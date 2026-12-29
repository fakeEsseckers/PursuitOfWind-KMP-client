package io.github.esseckers.pursuitofwind.app.navigation

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventDispatcherOwner
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import io.github.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme
import io.github.esseckers.pursuitofwind.core.map.SpotMap
import io.github.esseckers.pursuitofwind.data.fake.ControllableClock
import io.github.esseckers.pursuitofwind.data.model.AppLanguage
import io.github.esseckers.pursuitofwind.data.repository.AccountRepository
import io.github.esseckers.pursuitofwind.data.repository.PreferencesRepository
import io.github.esseckers.pursuitofwind.data.repository.ProfileRepository
import io.github.esseckers.pursuitofwind.data.repository.SpotRepository
import io.github.esseckers.pursuitofwind.feature.spotdetail.SATURDAY
import io.github.esseckers.pursuitofwind.feature.spotdetail.alex
import io.github.esseckers.pursuitofwind.feature.spotdetail.at
import io.github.esseckers.pursuitofwind.testing.ScriptedSpotMap
import io.github.esseckers.pursuitofwind.testing.addSpot
import io.github.esseckers.pursuitofwind.testing.releaseMainDispatcher
import io.github.esseckers.pursuitofwind.testing.testGraph
import io.github.esseckers.pursuitofwind.testing.useMainDispatcher
import io.github.esseckers.pursuitofwind.testing.value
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
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * Deleting the account from the Profile tab, through the real screens and data layer: the app starts over at Welcome,
 * with nothing of the old rider, and back from there leaves the app. The same happens to a rider the server has forgotten
 * ([StartOverWhenForgotten]).
 */
@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
class AccountDeletionNavigationTest {
    private val clock = ControllableClock(at(SATURDAY, 8))
    private val lazyGraph = lazy { signedInGraph() }
    private val graph by lazyGraph
    private val viewModels = ViewModelStore()
    private val owner =
        object : ViewModelStoreOwner {
            override val viewModelStore = viewModels
        }
    private val systemLocale = Locale.getDefault()

    /** The app of a rider who has a profile and a spot. */
    private fun signedInGraph() =
        testGraph(clock).also { graph ->
            // See AppNavigationTest: the desktop test runtime has no main dispatcher.
            runBlocking {
                graph.koin
                    .get<ProfileRepository>()
                    .save(alex())
                    .value()
            }
            graph.addSpot()
        }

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

    private fun ComposeUiTest.waitFor(tag: String) {
        waitUntil(timeoutMillis = TIMEOUT_MS) { onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun ComposeUiTest.show(back: SystemBack) {
        // Made here, on the test's thread: its set-up waits for the data layer, which a composition must not.
        val graph = graph
        setContent {
            KoinIsolatedContext(graph) {
                CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
                    CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides back) { PursuitOfWindTheme { AppNavigation() } }
                }
            }
        }
    }

    private fun ComposeUiTest.deleteFromProfileTab() {
        waitFor("today.header")
        onNodeWithTag("tab.profile").performClick()
        waitFor("profile.form")
        onNodeWithTag("profile.delete").performScrollTo().performClick()
        onNodeWithTag("profile.deleteDialog.confirm").performClick()
        waitFor("welcome")
    }

    @Test
    fun `after the deletion the app shows Welcome with no tabs and back from there leaves the app`() =
        runComposeUiTest {
            val back = SystemBack()
            show(back)
            val oldUser =
                graph.koin
                    .get<AccountRepository>()
                    .userId.value

            deleteFromProfileTab()

            onNodeWithTag("welcome").assertIsDisplayed()
            onNodeWithTag("tab.today").assertDoesNotExist()
            onNodeWithTag("profile.deleteDialog").assertDoesNotExist()
            assertNotNull(oldUser)
            assertNull(
                graph.koin
                    .get<AccountRepository>()
                    .userId.value,
            )
            // One entry: system back has nothing to pop, so Welcome stays for the system to close the app from.
            runOnIdle { back.input.backCompleted() }
            waitForIdle()
            onNodeWithTag("welcome").assertIsDisplayed()
            onNodeWithTag("profile.form").assertDoesNotExist()
            onNodeWithTag("today.header").assertDoesNotExist()
        }

    @Test
    fun `the rider goes through onboarding again and sees nothing of the old one`() =
        runComposeUiTest {
            show(SystemBack())
            val oldUser =
                graph.koin
                    .get<AccountRepository>()
                    .userId.value
            deleteFromProfileTab()

            onNodeWithTag("welcome.start").performScrollTo().performClick()
            waitFor("profile.form")
            // An empty form, not Alex's.
            onNodeWithTag("profile.weight").assert(hasText(""))
            onNodeWithTag("profile.weight").performTextInput("70")
            onNodeWithTag("profile.save").performClick()

            // The first step again, the map with nothing on it: Alex's Nordstrand Bay is gone.
            waitFor("map")
            onNodeWithTag("today.header").assertDoesNotExist()
            val map = graph.koin.get<SpotMap>() as ScriptedSpotMap
            assertEquals(emptyList(), runOnIdle { map.shown?.markers })
            runBlocking {
                assertEquals(
                    emptyList(),
                    graph.koin
                        .get<SpotRepository>()
                        .spots
                        .first()
                        .value,
                )
                assertNotEquals(
                    oldUser,
                    graph.koin
                        .get<AccountRepository>()
                        .signIn()
                        .value(),
                )
            }
        }

    @Test
    fun `the language the rider had stays`() =
        runComposeUiTest {
            runBlocking {
                graph.koin
                    .get<PreferencesRepository>()
                    .setLanguage(AppLanguage.RUSSIAN)
                    .value()
            }
            show(SystemBack())

            waitFor("today.header")
            onNodeWithTag("tab.profile").performClick()
            waitFor("profile.form")
            onNodeWithTag("profile.delete").performScrollTo().assert(hasText("Удалить аккаунт")).performClick()
            onNodeWithTag("profile.deleteDialog.confirm").performClick()
            waitFor("welcome")

            onNodeWithTag("welcome.start").assert(hasText("Начать"))
            runBlocking {
                assertEquals(
                    AppLanguage.RUSSIAN,
                    graph.koin
                        .get<PreferencesRepository>()
                        .language
                        .first(),
                )
            }
        }

    @Test
    fun `an account that goes while another screen is open starts the app over`() =
        runComposeUiTest {
            show(SystemBack())
            waitFor("today.header")
            onNodeWithTag("tab.spots").performClick()
            waitFor("myspots.list")

            runBlocking {
                graph.koin
                    .get<AccountRepository>()
                    .deleteAccount()
                    .value()
            }

            waitFor("welcome")
            onNodeWithTag("myspots.list").assertDoesNotExist()
            onNodeWithTag("tab.today").assertDoesNotExist()
        }

    @Test
    fun `a rider the server does not know any more starts over although the app was restored on Today`() =
        runComposeUiTest {
            val forgotten = testGraph(clock)
            try {
                setContent {
                    KoinIsolatedContext(forgotten) {
                        CompositionLocalProvider(LocalViewModelStoreOwner provides owner) {
                            PursuitOfWindTheme { AppNavigation(start = Destination.Today, language = AppLanguage.ENGLISH) }
                        }
                    }
                }

                waitFor("welcome")
                onNodeWithTag("today.header").assertDoesNotExist()
            } finally {
                viewModels.clear()
                forgotten.close()
            }
        }

    private class SystemBack : NavigationEventDispatcherOwner {
        val input = DirectNavigationEventInput()
        override val navigationEventDispatcher = NavigationEventDispatcher().apply { addInput(input) }
    }

    private companion object {
        /** Room, DataStore and the HTTP engine run on real threads here; leave room for a cold JVM on CI. */
        const val TIMEOUT_MS = 10_000L
    }
}
