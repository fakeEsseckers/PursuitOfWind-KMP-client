package id.esseckers.pursuitofwind.feature.windquestion.presentation.viewmodel

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import id.esseckers.pursuitofwind.core.AppFeatures
import id.esseckers.pursuitofwind.core.mvi.MviViewModel
import id.esseckers.pursuitofwind.data.fake.ControllableClock
import id.esseckers.pursuitofwind.data.fake.FakePursuitOfWindServer
import id.esseckers.pursuitofwind.data.fake.NetworkMode
import id.esseckers.pursuitofwind.data.model.WindAnswer
import id.esseckers.pursuitofwind.data.repository.AccountRepository
import id.esseckers.pursuitofwind.data.repository.ForecastRepository
import id.esseckers.pursuitofwind.data.repository.ProfileRepository
import id.esseckers.pursuitofwind.data.repository.SpotRepository
import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.feature.spotdetail.NORDSTRAND
import id.esseckers.pursuitofwind.feature.today.BERLIN
import id.esseckers.pursuitofwind.feature.today.SATURDAY
import id.esseckers.pursuitofwind.feature.today.THURSDAY
import id.esseckers.pursuitofwind.feature.today.THURSDAY_8AM
import id.esseckers.pursuitofwind.feature.today.alex
import id.esseckers.pursuitofwind.feature.today.at
import id.esseckers.pursuitofwind.feature.windquestion.presentation.model.WindQuestionIntent
import id.esseckers.pursuitofwind.feature.windquestion.presentation.model.WindQuestionState
import id.esseckers.pursuitofwind.testing.HeldRequests
import id.esseckers.pursuitofwind.testing.WatchedWindQuestions
import id.esseckers.pursuitofwind.testing.addSpot
import id.esseckers.pursuitofwind.testing.releaseMainDispatcher
import id.esseckers.pursuitofwind.testing.testGraph
import id.esseckers.pursuitofwind.testing.useMainDispatcher
import id.esseckers.pursuitofwind.testing.value
import io.ktor.client.engine.HttpClientEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.koin.core.Koin
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The question about the wind on the real data layer: when it comes, when it does not, and where the answer goes. */
@OptIn(ExperimentalCoroutinesApi::class)
class WindQuestionViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = ControllableClock(THURSDAY_8AM)
    private val reports = HeldRequests { it.url.encodedPath.endsWith("/wind-reports") }
    private var askAfter: Duration? = null
    private val lazyGraph =
        lazy {
            testGraph(
                clock,
                module { single<HttpClientEngine> { reports.engine(get<FakePursuitOfWindServer>()) } },
                features = AppFeatures(windQuestionAfter = askAfter),
            )
        }
    private val koin: Koin get() = lazyGraph.value.koin
    private val server get() = koin.get<FakePursuitOfWindServer>()
    private val viewModels = ViewModelStore()

    /** How many times the test opened the app. */
    private var opened = 0
    private val watched by lazy { WatchedWindQuestions(koin.get()) }

    @BeforeTest
    fun setMainDispatcher() {
        useMainDispatcher(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        viewModels.clear()
        if (lazyGraph.isInitialized()) koin.close()
        releaseMainDispatcher()
    }

    private fun viewModel(): WindQuestionViewModel =
        ViewModelProvider.create(
            viewModels,
            viewModelFactory { initializer { WindQuestionViewModel(repository = watched, clock = clock, riderZone = { BERLIN }) } },
        )[WindQuestionViewModel::class]

    /** A rider with Nordstrand Bay, where the wind of the test graph is good every day, and its forecast. */
    private suspend fun riderWithForecast() {
        koin.get<ProfileRepository>().save(alex()).value()
        lazyGraph.value.addSpot()
        koin.get<ForecastRepository>().refresh(NORDSTRAND).value()
    }

    @Test
    fun `after the session the rider is asked when they open the app again and the answer is sent once`() =
        runTest(dispatcher) {
            riderWithForecast()
            val viewModel = viewModel()

            opened(viewModel) {
                assertNull(expectMostRecentItem().question)
                viewModel.plan(NORDSTRAND)
                // The session is over, but the rider is in the middle of something: nothing comes up.
                clock.set(at(THURSDAY, 21))
                advanceTimeBy(10.minutes)
                expectNoEvents()
            }
            opened(viewModel) {
                val question = assertNotNull(expectMostRecentItem().question)
                assertEquals("Nordstrand Bay", question.spotName)
                assertEquals(18 to 18, question.windLow to question.windHigh)

                viewModel.onIntent(WindQuestionIntent.Answer(WindAnswer.WEAKER))
                viewModel.onIntent(WindQuestionIntent.Answer(WindAnswer.STRONGER))
                assertNull(awaitItem().question)
            }

            waitUntil { watched.answers.size == 1 }
            opened(viewModel) { assertNull(expectMostRecentItem().question) }
            assertTrue("\"WEAKER\"" in reports.taken.single(), "${reports.taken}")
        }

    @Test
    fun `before the session is over opening the app asks nothing`() =
        runTest(dispatcher) {
            riderWithForecast()
            val viewModel = viewModel()
            opened(viewModel) { viewModel.plan(NORDSTRAND) }

            clock.set(at(THURSDAY, 12))

            opened(viewModel) { assertNull(expectMostRecentItem().question) }
        }

    @Test
    fun `a build for testing asks as soon as its time has passed`() =
        runTest(dispatcher) {
            askAfter = 30.seconds
            riderWithForecast()
            val viewModel = viewModel()
            opened(viewModel) { viewModel.plan(NORDSTRAND) }

            clock.advanceBy(29.seconds)
            opened(viewModel) { assertNull(expectMostRecentItem().question) }
            clock.advanceBy(1.seconds)

            opened(viewModel) { assertNotNull(expectMostRecentItem().question) }
        }

    @Test
    fun `a question put off comes back the next time and no more after three days`() =
        runTest(dispatcher) {
            riderWithForecast()
            val viewModel = viewModel()
            opened(viewModel) { viewModel.plan(NORDSTRAND) }
            clock.set(at(THURSDAY, 21))

            opened(viewModel) {
                expectMostRecentItem()
                viewModel.onIntent(WindQuestionIntent.Later)
                assertNull(awaitItem().question)
            }
            opened(viewModel) { assertNotNull(expectMostRecentItem().question) }
            assertEquals(0, reports.sent)

            clock.set(at(SATURDAY, 21) + 1.days)
            opened(viewModel) { assertNull(expectMostRecentItem().question) }
        }

    @Test
    fun `an answer given without a connection goes out when the app is opened with one`() =
        runTest(dispatcher) {
            riderWithForecast()
            val viewModel = viewModel()
            opened(viewModel) { viewModel.plan(NORDSTRAND) }
            clock.set(at(THURSDAY, 21))
            server.networkMode = NetworkMode.OFFLINE
            opened(viewModel) {
                expectMostRecentItem()
                viewModel.onIntent(WindQuestionIntent.Answer(WindAnswer.AS_FORECAST))
                assertNull(awaitItem().question)
            }
            waitUntil { watched.answers.size == 1 }

            server.networkMode = NetworkMode.NORMAL
            assertEquals(emptyList(), reports.taken)
            opened(viewModel) {}
            assertEquals(1, reports.taken.size)
            opened(viewModel) {}
            assertEquals(1, reports.taken.size)
        }

    @Test
    fun `a deleted spot is not asked about and neither is one that was never the rider's`() =
        runTest(dispatcher) {
            riderWithForecast()
            val viewModel = viewModel()
            opened(viewModel) { viewModel.plan(NORDSTRAND) }
            viewModel.onPlanned(SpotId("gone"), date = null)
            koin.get<SpotRepository>().remove(NORDSTRAND).value()
            clock.set(at(THURSDAY, 21))

            opened(viewModel) { assertNull(expectMostRecentItem().question) }
        }

    @Test
    fun `a question that waits for its screen goes with its spot`() =
        runTest(dispatcher) {
            riderWithForecast()
            val viewModel = viewModel()
            opened(viewModel) { viewModel.plan(NORDSTRAND) }
            clock.set(at(THURSDAY, 21))

            opened(viewModel) {
                assertNotNull(expectMostRecentItem().question)
                koin.get<SpotRepository>().remove(NORDSTRAND).value()
                assertNull(awaitItem().question)
            }
        }

    @Test
    fun `a question that waits for its screen goes with the account`() =
        runTest(dispatcher) {
            riderWithForecast()
            val viewModel = viewModel()
            opened(viewModel) { viewModel.plan(NORDSTRAND) }
            clock.set(at(THURSDAY, 21))

            opened(viewModel) {
                assertNotNull(expectMostRecentItem().question)
                koin.get<AccountRepository>().deleteAccount().value()
                assertNull(awaitItem().question)
            }
        }

    /** Tells the view model the rider sets out for [spotId] today, and waits until that is kept. */
    private suspend fun WindQuestionViewModel.plan(spotId: SpotId) {
        val before = watched.plans.size
        onPlanned(spotId, date = THURSDAY)
        waitUntil { watched.plans.size > before }
    }

    /**
     * The app on screen: [block] runs once everything that happens as it opens is done, then the app is left for long
     * enough to count as closed.
     */
    private suspend fun TestScope.opened(
        viewModel: WindQuestionViewModel,
        block: suspend ReceiveTurbine<WindQuestionState>.() -> Unit,
    ) {
        opened++
        viewModel.state.test(timeout = TURBINE_TIMEOUT) {
            waitUntil { watched.openings == opened }
            block()
            cancelAndIgnoreRemainingEvents()
        }
        advanceTimeBy(MviViewModel.STOP_AFTER + 1.seconds)
        runCurrent()
    }

    /** Waits, in real time, for work on the threads of the database, the settings file and the HTTP engine. */
    private suspend fun waitUntil(condition: () -> Boolean) {
        withContext(Dispatchers.Default) { withTimeout(TURBINE_TIMEOUT) { while (!condition()) delay(5) } }
    }

    private companion object {
        /** Room, DataStore and the HTTP engine run on real threads here; leave room for a cold JVM on CI. */
        val TURBINE_TIMEOUT = 10.seconds
    }
}
