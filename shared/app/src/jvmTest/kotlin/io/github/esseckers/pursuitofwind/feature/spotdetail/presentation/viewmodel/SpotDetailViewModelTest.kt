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
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.AddUi
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailIntent
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailState
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailState.Content
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailState.Missing
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotHeaderUi
import io.github.esseckers.pursuitofwind.testing.HeldRequests
import io.github.esseckers.pursuitofwind.testing.releaseMainDispatcher
import io.github.esseckers.pursuitofwind.testing.testGraph
import io.github.esseckers.pursuitofwind.testing.value
import io.ktor.client.engine.HttpClientEngine
import io.ktor.http.HttpMethod
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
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
    private val saltLagoon = SpotId("salt-lagoon")
    private val dispatcher = StandardTestDispatcher()
    private val clock = ControllableClock(at(SATURDAY, 8))
    private val follows = HeldRequests { it.method == HttpMethod.Put && it.url.encodedPath.startsWith("/v1/me/spots/") }
    private val catalogReads = HeldRequests { it.method == HttpMethod.Get && it.url.encodedPath == "/v1/spots/catalog" }
    private val nowhereForecast = HeldRequests { it.url.encodedPath == "/v1/spots/nowhere/forecast" }
    private val koin: Koin =
        testGraph(
            clock,
            module {
                single<HttpClientEngine> {
                    follows.engine(
                        catalogReads.engine(nowhereForecast.engine(get<FakePursuitOfWindServer>())),
                    )
                }
            },
        ).koin
    private val server get() = koin.get<FakePursuitOfWindServer>()
    private val viewModels = ViewModelStore()

    @BeforeTest
    fun setMainDispatcher() {
        Dispatchers.setMain(dispatcher)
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

    private suspend fun riderFollowingNordstrand() {
        koin.get<ProfileRepository>().save(alex()).value()
        koin.get<SpotRepository>().follow(NORDSTRAND, 2.hours, favorite = true).value()
    }

    @Test
    fun `a followed spot shows today from the current hour, with its drive in the header`() =
        runTest(dispatcher) {
            riderFollowingNordstrand()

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
                assertNull(ready.add)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a followed spot shows the day it was opened for`() =
        runTest(dispatcher) {
            riderFollowingNordstrand()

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
            riderFollowingNordstrand()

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
            riderFollowingNordstrand()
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
            riderFollowingNordstrand()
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
            riderFollowingNordstrand()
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
    fun `a spot of the catalog the rider does not follow shows its forecast and offers Add to mine`() =
        runTest(dispatcher) {
            riderFollowingNordstrand()

            viewModel(spotId = saltLagoon).state.test(timeout = TURBINE_TIMEOUT) {
                val ready = awaitReady()

                assertEquals(SpotHeaderUi("Salt Lagoon", null), ready.header)
                assertIs<Content.Ready>(ready.content)
                assertEquals(AddUi(busy = false, error = null, drive = 60.minutes), ready.add)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `adding the spot follows it as a favorite with the usual drive and the header shows the drive`() =
        runTest(dispatcher) {
            riderFollowingNordstrand()
            val viewModel = viewModel(spotId = saltLagoon)

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitReady()
                viewModel.onIntent(SpotDetailIntent.Add)
                val added = awaitState { it.header?.drive != null }

                assertEquals(60.minutes, added.header?.drive)
                assertNull(added.add)
                cancelAndIgnoreRemainingEvents()
            }
            val followed =
                koin
                    .get<SpotRepository>()
                    .mySpots
                    .first()
                    .value
                    .single { it.spot.id == saltLagoon }
            assertEquals(60.minutes to true, followed.drive to followed.favorite)
        }

    @Test
    fun `a rider who drives at most half an hour adds a spot with that drive and sees windows for it`() =
        runTest(dispatcher) {
            koin.get<ProfileRepository>().save(alex().let { it.copy(rider = it.rider.copy(maxDrive = 30.minutes)) }).value()
            koin.get<SpotRepository>().follow(NORDSTRAND, 20.minutes, favorite = true).value()
            val viewModel = viewModel(spotId = saltLagoon)

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                val ready = awaitReady()

                assertEquals(30.minutes, ready.add?.drive)
                viewModel.onIntent(SpotDetailIntent.Add)
                assertEquals(30.minutes, awaitState { it.header?.drive != null }.header?.drive)
                cancelAndIgnoreRemainingEvents()
            }
            val followed =
                koin
                    .get<SpotRepository>()
                    .mySpots
                    .first()
                    .value
                    .single { it.spot.id == saltLagoon }
            assertEquals(30.minutes, followed.drive)
        }

    @Test
    fun `a failed add says why and keeps the button, and another try works`() =
        runTest(dispatcher) {
            riderFollowingNordstrand()
            val viewModel = viewModel(spotId = saltLagoon)

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitReady()
                server.networkMode = NetworkMode.OFFLINE
                viewModel.onIntent(SpotDetailIntent.Add)
                val failed = awaitState { it.add?.error != null }

                assertEquals(AddUi(busy = false, error = Res.string.error_network, drive = 60.minutes), failed.add)
                assertNull(failed.header?.drive)

                server.networkMode = NetworkMode.NORMAL
                viewModel.onIntent(SpotDetailIntent.Add)
                assertEquals(60.minutes, awaitState { it.header?.drive != null }.header?.drive)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `adding twice at once sends one request`() =
        runTest(dispatcher) {
            riderFollowingNordstrand()
            val viewModel = viewModel(spotId = saltLagoon)
            val before = follows.sent

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitReady()
                viewModel.onIntent(SpotDetailIntent.Add)
                viewModel.onIntent(SpotDetailIntent.Add)
                awaitState { it.header?.drive != null }
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(1, follows.sent - before)
        }

    @Test
    fun `a spot in neither list is looked up once in the catalog and then says it is not found, without a forecast request`() =
        runTest(dispatcher) {
            riderFollowingNordstrand()

            viewModel(spotId = SpotId("nowhere")).state.test(timeout = TURBINE_TIMEOUT) {
                val missing = awaitState { it.content is Content.Missing }

                assertEquals(Content.Missing(Missing.SPOT), missing.content)
                assertNull(missing.header)
                assertNull(missing.add)
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(1, catalogReads.sent)
            assertEquals(0, nowhereForecast.sent)
        }

    @Test
    fun `an unknown spot offline shows the error and a retry looks again`() =
        runTest(dispatcher) {
            riderFollowingNordstrand()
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
