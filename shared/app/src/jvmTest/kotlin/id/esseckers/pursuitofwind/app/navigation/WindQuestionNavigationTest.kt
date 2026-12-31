package id.esseckers.pursuitofwind.app.navigation

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import id.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme
import id.esseckers.pursuitofwind.data.fake.ControllableClock
import id.esseckers.pursuitofwind.data.fake.FakePursuitOfWindServer
import id.esseckers.pursuitofwind.data.model.PlannedSession
import id.esseckers.pursuitofwind.data.model.WindAnswer
import id.esseckers.pursuitofwind.data.repository.ProfileRepository
import id.esseckers.pursuitofwind.data.repository.WindReportRepository
import id.esseckers.pursuitofwind.feature.spotdetail.NORDSTRAND
import id.esseckers.pursuitofwind.feature.spotdetail.SATURDAY
import id.esseckers.pursuitofwind.feature.spotdetail.SUNDAY
import id.esseckers.pursuitofwind.feature.spotdetail.alex
import id.esseckers.pursuitofwind.feature.spotdetail.at
import id.esseckers.pursuitofwind.feature.windquestion.domain.repository.WindQuestionRepository
import id.esseckers.pursuitofwind.testing.HeldRequests
import id.esseckers.pursuitofwind.testing.WatchedWindQuestions
import id.esseckers.pursuitofwind.testing.addSpot
import id.esseckers.pursuitofwind.testing.releaseMainDispatcher
import id.esseckers.pursuitofwind.testing.testGraph
import id.esseckers.pursuitofwind.testing.useMainDispatcher
import id.esseckers.pursuitofwind.testing.value
import id.esseckers.pursuitofwind.testing.waitForTag
import io.ktor.client.engine.HttpClientEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.koin.compose.KoinIsolatedContext
import org.koin.dsl.module
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant

/**
 * From "Route" or "Share" to "How was the wind?" with the app's real screens on the real data layer: which screens plan a
 * session, and that the question comes over Today, and only there, when the app is opened again after it.
 */
@OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
class WindQuestionNavigationTest {
    private val clock = ControllableClock(at(SATURDAY, 8))
    private val reports = HeldRequests { it.url.encodedPath == "/v1/spots/${NORDSTRAND.value}/wind-reports" }
    private val graph =
        testGraph(clock, module { single<HttpClientEngine> { reports.engine(get<FakePursuitOfWindServer>()) } }).also { graph ->
            // As in AppNavigationTest: the desktop test runtime has no main dispatcher.
            runBlocking {
                graph.koin
                    .get<ProfileRepository>()
                    .save(alex())
                    .value()
            }
            graph.addSpot()
        }
    private val questions = WatchedWindQuestions(graph.koin.get()).also { graph.koin.declare<WindQuestionRepository>(it) }
    private val viewModels = ViewModelStore()
    private val owner =
        object : ViewModelStoreOwner {
            override val viewModelStore = viewModels
        }
    private val systemLocale = Locale.getDefault()
    private var running by mutableStateOf(true)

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
    fun `Route on Today asks after the session over Today and the answer reaches the server`() =
        runComposeUiTest {
            showApp()
            pressOnToday("today.route.$SATURDAY")
            waitForPlans(1)

            reopen(at = at(SATURDAY, 22))

            waitForTag("windquestion")
            onNodeWithTag("windquestion.weaker").performScrollTo().performClick()
            waitUntil(timeoutMillis = TIMEOUT_MS) { questions.answers == listOf(WindAnswer.WEAKER) }
            assertEquals(1, reports.taken.size)
            onNodeWithTag("windquestion").assertDoesNotExist()
            assertEquals(emptyList(), sessions())
        }

    @Test
    fun `opened on another screen the app asks once the rider is on Today`() =
        runComposeUiTest {
            showApp()
            pressOnToday("today.share.$SATURDAY")
            waitForPlans(1)
            graph.koin.get<PendingLinks>().open("pursuitofwind://spot/${NORDSTRAND.value}?date=$SUNDAY")

            reopen(at = at(SATURDAY, 22))

            waitForTag("spot.ready")
            // The question is there and waits: the app has looked for it.
            waitUntil(timeoutMillis = TIMEOUT_MS) { questions.openings == 2 }
            waitForIdle()
            onNodeWithTag("windquestion").assertDoesNotExist()
            onNodeWithContentDescription("Back").performClick()
            waitForTag("windquestion")
        }

    @Test
    fun `a spot's card plans its next session and its forecast the one of the day on screen`() =
        runComposeUiTest {
            showApp()
            waitForTag("tab.spots")
            onNodeWithTag("tab.spots").performClick()
            waitForTag("myspots.share.spt_0001")

            onNodeWithTag("myspots.share.spt_0001").performClick()
            waitForPlans(1)
            assertEquals(listOf(at(SATURDAY, 10, 30)), sessions().map { it.start })
            onNodeWithTag("myspots.open.spt_0001").performClick()
            waitForTag("spot.ready")
            onNodeWithTag("spot.route").performClick()
            waitForPlans(2)

            assertEquals(listOf(NORDSTRAND to null, NORDSTRAND to SATURDAY), questions.plans)
        }

    private fun ComposeUiTest.pressOnToday(tag: String) {
        waitForTag(tag)
        onNodeWithTag("today.days").performScrollToNode(hasTestTag(tag))
        onNodeWithTag(tag).performClick()
    }

    /** What the app keeps to ask about. */
    private fun sessions(): List<PlannedSession> =
        runBlocking {
            graph.koin
                .get<WindReportRepository>()
                .planned
                .first()
        }

    private fun ComposeUiTest.waitForPlans(count: Int) {
        waitUntil(timeoutMillis = TIMEOUT_MS) { questions.plans.size == count }
    }

    /** Closes the app and starts it again [at] a later time, with what it kept on the phone. */
    private fun ComposeUiTest.reopen(at: Instant) {
        running = false
        waitForIdle()
        runOnIdle { viewModels.clear() }
        clock.set(at)
        running = true
    }

    private fun ComposeUiTest.showApp() {
        setContent {
            if (running) {
                KoinIsolatedContext(graph) {
                    CompositionLocalProvider(LocalViewModelStoreOwner provides owner) { PursuitOfWindTheme { AppNavigation() } }
                }
            }
        }
    }

    private companion object {
        /** Room, DataStore and the HTTP engine run on real threads here; leave room for a cold JVM on CI. */
        const val TIMEOUT_MS = 10_000L
    }
}
