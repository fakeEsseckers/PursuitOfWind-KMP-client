package io.github.esseckers.pursuitofwind.feature.today.presentation.viewmodel

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import io.github.esseckers.pursuitofwind.core.refresh.RefreshNotice
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.error_network
import io.github.esseckers.pursuitofwind.core.ui.DayLabel
import io.github.esseckers.pursuitofwind.data.fake.ControllableClock
import io.github.esseckers.pursuitofwind.data.fake.FakePursuitOfWindServer
import io.github.esseckers.pursuitofwind.data.fake.NetworkMode
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.data.repository.ForecastRepository
import io.github.esseckers.pursuitofwind.data.repository.ProfileRepository
import io.github.esseckers.pursuitofwind.data.repository.SpotRepository
import io.github.esseckers.pursuitofwind.engine.model.Reason
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spotdetail.NORDSTRAND
import io.github.esseckers.pursuitofwind.feature.today.BERLIN
import io.github.esseckers.pursuitofwind.feature.today.FRIDAY
import io.github.esseckers.pursuitofwind.feature.today.SATURDAY
import io.github.esseckers.pursuitofwind.feature.today.THURSDAY
import io.github.esseckers.pursuitofwind.feature.today.THURSDAY_8AM
import io.github.esseckers.pursuitofwind.feature.today.alex
import io.github.esseckers.pursuitofwind.feature.today.at
import io.github.esseckers.pursuitofwind.feature.today.hour
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.DayUi
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.TodayEffect
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.TodayIntent
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.TodayState
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.TodayState.Content
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.TodayState.Missing
import io.github.esseckers.pursuitofwind.feature.today.presentation.preview.TodayPreviewData
import io.github.esseckers.pursuitofwind.testing.addSpot
import io.github.esseckers.pursuitofwind.testing.releaseMainDispatcher
import io.github.esseckers.pursuitofwind.testing.testGraph
import io.github.esseckers.pursuitofwind.testing.useMainDispatcher
import io.github.esseckers.pursuitofwind.testing.value
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.koin.core.Koin
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

/**
 * The Today view model on the real data layer: the in-app fake backend over HTTP, in-memory Room, DataStore in a
 * temporary directory, wired by the app's own Koin modules. Only the forecast is made steady, so verdicts are known.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TodayViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = ControllableClock(THURSDAY_8AM)
    private val lazyGraph = lazy { testGraph(clock) }
    private val graph by lazyGraph
    private val koin: Koin get() = graph.koin
    private val server get() = koin.get<FakePursuitOfWindServer>()

    /** Owns the view models, so each test can clear its own before the database closes. */
    private val viewModels = ViewModelStore()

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

    private fun viewModel(): TodayViewModel =
        ViewModelProvider.create(
            viewModels,
            viewModelFactory { initializer { TodayViewModel(repository = koin.get(), clock = clock, riderZone = BERLIN) } },
        )[
            TodayViewModel::class,
        ]

    private suspend fun rider() {
        koin.get<ProfileRepository>().save(alex()).value()
    }

    private suspend fun riderWithSpot() {
        rider()
        graph.addSpot()
    }

    @Test
    fun `a new rider is asked for a profile`() =
        runTest(dispatcher) {
            viewModel().state.test(timeout = TURBINE_TIMEOUT) {
                assertEquals(Content.Empty(Missing.PROFILE), awaitState { it.content !is Content.Loading }.content)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a rider who has no spot is asked to add one`() =
        runTest(dispatcher) {
            rider()

            viewModel().state.test(timeout = TURBINE_TIMEOUT) {
                assertEquals(Content.Empty(Missing.SPOTS), awaitState { it.content !is Content.Loading }.content)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a spot added while Today is shown gets its forecast at once`() =
        runTest(dispatcher) {
            rider()

            viewModel().state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { it.content == Content.Empty(Missing.SPOTS) && !it.isRefreshing }
                // As the map does, while this screen stays observed below it.
                graph.addSpot()

                assertEquals(3, awaitState { it.days().size == 3 }.days().size)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a spot out of the forecast has no answer and gets it at once when it is back in`() =
        runTest(dispatcher) {
            riderWithSpot()
            val spots = koin.get<SpotRepository>()
            spots.setInForecast(NORDSTRAND, inForecast = false).value()

            viewModel().state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { it.content == Content.Empty(Missing.SPOTS_IN_FORECAST) && !it.isRefreshing }
                spots.setInForecast(NORDSTRAND, inForecast = true).value()

                assertEquals(3, awaitState { it.days().size == 3 }.days().size)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a spot moved while Today is shown gets the forecast of its new place at once`() =
        runTest(dispatcher) {
            riderWithSpot()

            viewModel().state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { it.days().size == 3 && !it.isRefreshing }
                val moved = koin.get<SpotRepository>().change(NORDSTRAND) { it.copy(location = GeoPoint(54.60, 8.35)) }.value()

                // The forecast of the old place went with the move, so what is cached now is the new one's.
                koin.get<ForecastRepository>().forecast(checkNotNull(moved).id).first { it.value.isNotEmpty() }
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a rider without kites gets the size to take on every day the moment they switch to rental kites`() =
        runTest(dispatcher) {
            val noKites = alex().let { it.copy(own = it.own.copy(quiverM2 = emptyList())) }
            koin.get<ProfileRepository>().save(noKites).value()
            graph.addSpot()

            viewModel().state.test(timeout = TURBINE_TIMEOUT) {
                val without = awaitState { it.days().size == 3 }.days().map { assertIs<DayUi.Go>(it) }
                assertTrue(without.all { it.kiteM2 == null }, without.map { it.kiteM2 }.toString())

                koin.get<ProfileRepository>().setRentalKites(true).value()

                val days = awaitState { state -> state.days().let { d -> d.size == 3 && d.all { it is DayUi.Go && it.kiteM2 != null } } }
                assertTrue(days.days().all { it is DayUi.Go })
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a spot with wind gives three GO days`() =
        runTest(dispatcher) {
            riderWithSpot()

            viewModel().state.test(timeout = TURBINE_TIMEOUT) {
                // The hours and the time they were fetched are two queries: the refresh can end between them.
                val ready = awaitState { it.days().size == 3 && !it.isRefreshing && it.updatedAgo != null }
                val days = ready.days().map { assertIs<DayUi.Go>(it) }

                assertEquals(listOf(THURSDAY, FRIDAY, SATURDAY), days.map { it.date })
                assertEquals(listOf(DayLabel.Today, DayLabel.Tomorrow), days.take(2).map { it.label })
                assertTrue(days.all { it.spotName == "Nordstrand Bay" && it.kiteM2 == 9.0 })
                assertTrue(days[0].leaveNow, "At 08:00 the 05:30 departure for today has passed")
                assertEquals(Duration.ZERO, ready.updatedAgo)
                assertNull(ready.notice)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `offline with nothing cached shows an error and a retry recovers`() =
        runTest(dispatcher) {
            server.networkMode = NetworkMode.OFFLINE
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                assertEquals(Content.Error(Res.string.error_network), awaitState { it.content is Content.Error }.content)

                server.networkMode = NetworkMode.NORMAL
                viewModel.onIntent(TodayIntent.Refresh)

                assertEquals(Content.Empty(Missing.PROFILE), awaitState { it.content is Content.Empty }.content)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `cached answers stay when a refresh fails and the screen says it is offline`() =
        runTest(dispatcher) {
            riderWithSpot()
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { it.content is Content.Ready && !it.isRefreshing }
                server.networkMode = NetworkMode.OFFLINE
                viewModel.onIntent(TodayIntent.Refresh)

                val offline = awaitState { it.notice != null }
                assertEquals(RefreshNotice.OFFLINE, offline.notice)
                assertIs<Content.Ready>(offline.content)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `answers follow the clock while the screen is open`() =
        runTest(dispatcher) {
            riderWithSpot()

            viewModel().state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { it.content is Content.Ready && !it.isRefreshing }
                clock.set(at(THURSDAY, 20))

                val evening = awaitState { (it.content as? Content.Ready)?.days?.first() is DayUi.NoGo }
                val today = assertIs<DayUi.NoGo>(assertIs<Content.Ready>(evening.content).days.first())
                assertEquals(Reason.WINDOW_TOO_SHORT, today.reason)
                assertEquals(RefreshNotice.STALE, evening.notice)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `coming back to the screen after half an hour refreshes it`() =
        runTest(dispatcher) {
            riderWithSpot()
            val viewModel = viewModel()
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { it.content is Content.Ready && !it.isRefreshing }
                cancelAndIgnoreRemainingEvents()
            }

            advanceTimeBy(10.seconds) // away long enough for the state to stop being shared
            clock.advanceBy(1.hours)

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                // An hour later the cached forecast is an hour old; the refresh on return makes it current again.
                awaitState { it.content is Content.Ready && it.updatedAgo == Duration.ZERO && !it.isRefreshing }
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `opening a spot asks the app to navigate there once`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.onIntent(TodayIntent.OpenSpot(SpotId("nordstrand-bay"), SATURDAY))

            viewModel.effects.test(timeout = TURBINE_TIMEOUT) {
                assertEquals(TodayEffect.OpenSpot(SpotId("nordstrand-bay"), SATURDAY), awaitItem())
                expectNoEvents()
            }
        }

    @Test
    fun `asking for a route asks the app to open it once, with the spot's place`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.onIntent(TodayIntent.OpenRoute(GeoPoint(54.5, 8.8)))

            viewModel.effects.test(timeout = TURBINE_TIMEOUT) {
                assertEquals(TodayEffect.OpenRoute(GeoPoint(54.5, 8.8)), awaitItem())
                expectNoEvents()
            }
        }

    @Test
    fun `sharing a day asks the app to offer its message once`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.onIntent(TodayIntent.Share(TodayPreviewData.saturdayOn))

            viewModel.effects.test(timeout = TURBINE_TIMEOUT) {
                assertEquals(TodayEffect.Share(TodayPreviewData.saturdayOn), awaitItem())
                expectNoEvents()
            }
        }

    @Test
    fun `the credit to the forecast's source asks the app to open its site once`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.onIntent(TodayIntent.OpenForecastSource)

            viewModel.effects.test(timeout = TURBINE_TIMEOUT) {
                assertEquals(TodayEffect.OpenForecastSource, awaitItem())
                expectNoEvents()
            }
        }

    @Test
    fun `what is missing opens where to add it`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.onIntent(TodayIntent.SetUpProfile)
            viewModel.onIntent(TodayIntent.AddSpot)
            viewModel.onIntent(TodayIntent.ChooseSpots)

            viewModel.effects.test(timeout = TURBINE_TIMEOUT) {
                assertEquals(TodayEffect.OpenProfile, awaitItem())
                assertEquals(TodayEffect.AddSpot, awaitItem())
                assertEquals(TodayEffect.OpenSpots, awaitItem())
                expectNoEvents()
            }
        }

    @Test
    fun `the app graph creates the view model of the Today screen`() =
        runTest(dispatcher) {
            val fromGraph = ViewModelProvider.create(viewModels, viewModelFactory { initializer { koin.get<TodayViewModel>() } })

            assertIs<TodayViewModel>(fromGraph[TodayViewModel::class])
        }

    private suspend fun ReceiveTurbine<TodayState>.awaitState(predicate: (TodayState) -> Boolean): TodayState {
        while (true) {
            val state = awaitItem()
            if (predicate(state)) return state
        }
    }

    private fun TodayState.days(): List<DayUi> = (content as? Content.Ready)?.days.orEmpty()

    private companion object {
        /** Room, DataStore and the HTTP engine run on real threads here; leave room for a cold JVM on CI. */
        val TURBINE_TIMEOUT = 10.seconds
    }
}
