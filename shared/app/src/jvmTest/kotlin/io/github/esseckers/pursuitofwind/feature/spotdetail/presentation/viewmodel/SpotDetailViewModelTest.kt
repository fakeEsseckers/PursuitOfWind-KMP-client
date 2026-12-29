package io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.viewmodel

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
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
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.engine.model.Verdict
import io.github.esseckers.pursuitofwind.feature.spotdetail.BERLIN
import io.github.esseckers.pursuitofwind.feature.spotdetail.FRIDAY
import io.github.esseckers.pursuitofwind.feature.spotdetail.NORDSTRAND
import io.github.esseckers.pursuitofwind.feature.spotdetail.SATURDAY
import io.github.esseckers.pursuitofwind.feature.spotdetail.SUNDAY
import io.github.esseckers.pursuitofwind.feature.spotdetail.alex
import io.github.esseckers.pursuitofwind.feature.spotdetail.at
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailIntent
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailState
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailState.Content
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailState.Missing
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotHeaderUi
import io.github.esseckers.pursuitofwind.testing.HeldRequests
import io.github.esseckers.pursuitofwind.testing.addSpot
import io.github.esseckers.pursuitofwind.testing.releaseMainDispatcher
import io.github.esseckers.pursuitofwind.testing.testGraph
import io.github.esseckers.pursuitofwind.testing.useMainDispatcher
import io.github.esseckers.pursuitofwind.testing.value
import io.ktor.client.engine.HttpClientEngine
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime
import org.koin.core.Koin
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * The spot detail view model on the real data layer: the in-app fake backend over HTTP, in-memory Room, DataStore,
 * wired by the app's own Koin modules, with steady 18 kn from 240° at every spot.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SpotDetailViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = ControllableClock(at(SATURDAY, 8))
    private val spotReads = HeldRequests { it.method == HttpMethod.Get && it.url.encodedPath == "/v1/spots" }
    private val nordstrandForecast = HeldRequests { it.url.encodedPath == "/v1/spots/spt_0001/forecast" }
    private val nowhereForecast = HeldRequests { it.url.encodedPath == "/v1/spots/nowhere/forecast" }
    private val graph =
        testGraph(
            clock,
            module {
                single<HttpClientEngine> {
                    spotReads.engine(nordstrandForecast.engine(nowhereForecast.engine(get<FakePursuitOfWindServer>())))
                }
            },
        )
    private val koin: Koin = graph.koin
    private val server get() = koin.get<FakePursuitOfWindServer>()
    private val viewModels = ViewModelStore()

    @BeforeTest
    fun setMainDispatcher() {
        useMainDispatcher(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        viewModels.clear()
        koin.close()
        releaseMainDispatcher()
    }

    private fun viewModel(
        spotId: SpotId = NORDSTRAND,
        date: LocalDate? = null,
    ): SpotDetailViewModel =
        ViewModelProvider.create(
            viewModels,
            viewModelFactory {
                initializer {
                    SpotDetailViewModel(
                        spotId = spotId,
                        date = date,
                        repository = koin.get(),
                        clock = clock,
                    )
                }
            },
        )[SpotDetailViewModel::class]

    private suspend fun riderWithNordstrand() {
        koin.get<ProfileRepository>().save(alex()).value()
        graph.addSpot()
    }

    @Test
    fun `a spot shows today from the current hour, with its drive in the header`() =
        runTest(dispatcher) {
            riderWithNordstrand()

            viewModel().state.test(timeout = TURBINE_TIMEOUT) {
                val ready = awaitReady()
                val content = ready.content as Content.Ready

                assertEquals(SpotHeaderUi("Nordstrand Bay", 2.hours), ready.header)
                assertEquals(DayLabel.Today, content.day)
                assertEquals(
                    at(SATURDAY, 8),
                    content.chart.hours
                        .first()
                        .start,
                )
                assertEquals(
                    at(SATURDAY, 23),
                    content.chart.hours
                        .last()
                        .start,
                )
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a spot shows the day it was opened for`() =
        runTest(dispatcher) {
            riderWithNordstrand()

            viewModel(date = SUNDAY).state.test(timeout = TURBINE_TIMEOUT) {
                val ready = awaitReady()
                val content = ready.content as Content.Ready

                assertEquals(DayLabel.Tomorrow, content.day)
                assertEquals(
                    at(SUNDAY, 0),
                    content.chart.hours
                        .first()
                        .start,
                )
                assertEquals(
                    SUNDAY,
                    content.selected.start
                        .toLocalDateTime(BERLIN)
                        .date,
                )
                assertEquals(Verdict.GO, content.selected.verdict)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a day in the past shows today`() =
        runTest(dispatcher) {
            riderWithNordstrand()

            viewModel(date = FRIDAY).state.test(timeout = TURBINE_TIMEOUT) {
                val content = awaitReady().content as Content.Ready

                assertEquals(DayLabel.Today, content.day)
                assertEquals(
                    at(SATURDAY, 8),
                    content.chart.hours
                        .first()
                        .start,
                )
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a tap on an hour shows its details`() =
        runTest(dispatcher) {
            riderWithNordstrand()
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitReady()
                viewModel.onIntent(SpotDetailIntent.SelectHour(at(SATURDAY, 20)))
                val evening = awaitState { (it.content as? Content.Ready)?.selected?.start == at(SATURDAY, 20) }

                assertEquals(Verdict.NO_GO, (evening.content as Content.Ready).selected.verdict)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a forecast fetched minutes ago is not fetched again`() =
        runTest(dispatcher) {
            riderWithNordstrand()
            koin.get<ForecastRepository>().refresh(NORDSTRAND).value()

            viewModel().state.test(timeout = TURBINE_TIMEOUT) {
                val states = mutableListOf<SpotDetailState>()
                do states += awaitItem() while (states.last().content !is Content.Ready)

                assertFalse(states.any { it.isRefreshing })
                assertEquals(
                    null,
                    states
                        .last()
                        .inputs.refresh.startedAt,
                )
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `offline with nothing cached shows an error and a retry recovers`() =
        runTest(dispatcher) {
            riderWithNordstrand()
            server.networkMode = NetworkMode.OFFLINE
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                assertEquals(Content.Error(Res.string.error_network), awaitState { it.content is Content.Error }.content)
                server.networkMode = NetworkMode.NORMAL
                viewModel.onIntent(SpotDetailIntent.Refresh)
                awaitReady()
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a spot that is not the rider's is looked up once and then says it is not found, without a forecast request`() =
        runTest(dispatcher) {
            riderWithNordstrand()

            viewModel(spotId = SpotId("nowhere")).state.test(timeout = TURBINE_TIMEOUT) {
                val missing = awaitState { it.content is Content.Missing }

                assertEquals(Content.Missing(Missing.SPOT), missing.content)
                assertNull(missing.header)
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(1, spotReads.sent)
            assertEquals(0, nowhereForecast.sent)
        }

    @Test
    fun `a spot added on another device is found when a link opens it here`() =
        runTest(dispatcher) {
            koin.get<ProfileRepository>().save(alex()).value()
            val added = graph.addSpot()
            // This device last asked for the spots before that one was there.
            spotReads.answered = """{"items":[]}"""
            koin.get<SpotRepository>().refresh().value()
            spotReads.answered = null

            viewModel(spotId = added.id).state.test(timeout = TURBINE_TIMEOUT) {
                assertEquals(SpotHeaderUi("Nordstrand Bay", 2.hours), awaitReady().header)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `an unknown spot offline shows the error and a retry looks again`() =
        runTest(dispatcher) {
            riderWithNordstrand()
            server.networkMode = NetworkMode.OFFLINE
            val viewModel = viewModel(spotId = SpotId("nowhere"))

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                assertEquals(Content.Error(Res.string.error_network), awaitState { it.content is Content.Error }.content)
                server.networkMode = NetworkMode.NORMAL
                viewModel.onIntent(SpotDetailIntent.Refresh)
                assertEquals(Content.Missing(Missing.SPOT), awaitState { it.content is Content.Missing }.content)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a spot deleted while its fresh forecast is shown is not found`() =
        runTest(dispatcher) {
            riderWithNordstrand()
            koin.get<ForecastRepository>().refresh(NORDSTRAND).value()

            viewModel().state.test(timeout = TURBINE_TIMEOUT) {
                assertFalse(awaitReady().inputs.refresh.finished, "A fresh forecast is not fetched again")
                koin.get<SpotRepository>().remove(NORDSTRAND).value()

                // The spot and its hours are read apart, so the hours can be seen gone a moment before the spot is.
                assertEquals(Content.Missing(Missing.SPOT), awaitState { it.content is Content.Missing }.content)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a spot moved while its forecast is shown gets the forecast of the new place`() =
        runTest(dispatcher) {
            riderWithNordstrand()
            val there = GeoPoint(54.60, 8.35)

            viewModel().state.test(timeout = TURBINE_TIMEOUT) {
                awaitReady()
                koin.get<SpotRepository>().change(NORDSTRAND) { it.copy(location = there) }.value()

                val moved = awaitState { it.inputs.place == there && it.content is Content.Ready && !it.isRefreshing }
                assertEquals(there, moved.route)
                assertEquals(2, nordstrandForecast.sent)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a moved spot whose forecast cannot be fetched says so and waits for a pull`() =
        runTest(dispatcher) {
            riderWithNordstrand()

            viewModel().state.test(timeout = TURBINE_TIMEOUT) {
                awaitReady()
                nordstrandForecast.refused = HttpStatusCode.UnprocessableEntity
                koin.get<SpotRepository>().change(NORDSTRAND) { it.copy(location = GeoPoint(54.60, 8.35)) }.value()

                awaitState { it.content is Content.Error && it.inputs.refresh.error != null }
                runCurrent()
                assertEquals(2, nordstrandForecast.sent)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `the app graph creates the view model with its spot and day`() =
        runTest(dispatcher) {
            val fromGraph =
                ViewModelProvider.create(
                    viewModels,
                    viewModelFactory { initializer { koin.get<SpotDetailViewModel> { parametersOf(NORDSTRAND, SATURDAY) } } },
                )

            val viewModel = assertIs<SpotDetailViewModel>(fromGraph[SpotDetailViewModel::class])
            assertEquals(NORDSTRAND, viewModel.state.value.inputs.spotId)
        }

    private suspend fun ReceiveTurbine<SpotDetailState>.awaitReady(): SpotDetailState =
        awaitState {
            it.content is Content.Ready &&
                !it.isRefreshing
        }

    private suspend fun ReceiveTurbine<SpotDetailState>.awaitState(predicate: (SpotDetailState) -> Boolean): SpotDetailState {
        while (true) {
            val state = awaitItem()
            if (predicate(state)) return state
        }
    }

    private companion object {
        /** Room, DataStore and the HTTP engine run on real threads here; leave room for a cold JVM on CI. */
        val TURBINE_TIMEOUT = 10.seconds
    }
}
