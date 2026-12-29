package io.github.esseckers.pursuitofwind.feature.spots.presentation.viewmodel

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.error_network
import io.github.esseckers.pursuitofwind.data.fake.ControllableClock
import io.github.esseckers.pursuitofwind.data.fake.FakePursuitOfWindServer
import io.github.esseckers.pursuitofwind.data.fake.NetworkMode
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.data.repository.SpotRepository
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spotdetail.NORDSTRAND
import io.github.esseckers.pursuitofwind.feature.spotdetail.SATURDAY
import io.github.esseckers.pursuitofwind.feature.spotdetail.at
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.MySpotUi
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsEffect
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsIntent
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState.Content
import io.github.esseckers.pursuitofwind.testing.HeldRequests
import io.github.esseckers.pursuitofwind.testing.addSpot
import io.github.esseckers.pursuitofwind.testing.releaseMainDispatcher
import io.github.esseckers.pursuitofwind.testing.testGraph
import io.github.esseckers.pursuitofwind.testing.useMainDispatcher
import io.github.esseckers.pursuitofwind.testing.value
import io.ktor.client.engine.HttpClientEngine
import io.ktor.http.HttpMethod
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.koin.core.Koin
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The Spots tab's view model on the real data layer: the in-app fake backend over HTTP and in-memory Room. */
@OptIn(ExperimentalCoroutinesApi::class)
class SpotsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = ControllableClock(at(SATURDAY, 8))
    private val adds = HeldRequests { it.method == HttpMethod.Post && it.url.encodedPath == "/v1/spots" }
    private val graph =
        testGraph(clock, module { single<HttpClientEngine> { adds.engine(get<FakePursuitOfWindServer>()) } })
    private val koin: Koin = graph.koin
    private val server get() = koin.get<FakePursuitOfWindServer>()
    private val spots get() = koin.get<SpotRepository>()
    private val viewModels = ViewModelStore()

    /** The id of the second spot the fake backend adds. */
    private val saltLagoon = SpotId("spt_0002")

    @BeforeTest
    fun setMainDispatcher() {
        useMainDispatcher(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        // A test that failed while a request was held must not leave its request waiting.
        adds.release()
        viewModels.clear()
        koin.close()
        releaseMainDispatcher()
    }

    private fun viewModel(): SpotsViewModel =
        ViewModelProvider.create(
            viewModels,
            viewModelFactory { initializer { SpotsViewModel(repository = koin.get()) } },
        )[
            SpotsViewModel::class,
        ]

    /** Nordstrand Bay 2 h away and Salt Lagoon 2 h 40 min away. */
    private fun twoSpots() {
        graph.addSpot()
        graph.addSpot("Salt Lagoon", 160.minutes, GeoPoint(53.0712, 8.2156))
    }

    /** What the server has, not only this device's cache. */
    private suspend fun savedSpots(): List<Pair<String, Int>> {
        spots.refresh().value()
        return spots.spots
            .first()
            .value
            .map { it.name to it.drive.inWholeMinutes.toInt() }
    }

    @Test
    fun `the spots show by name after the first refresh`() =
        runTest(dispatcher) {
            twoSpots()

            viewModel().state.test(timeout = TURBINE_TIMEOUT) {
                val ready = awaitSettled()

                assertEquals(listOf("Nordstrand Bay", "Salt Lagoon"), ready.spots().map { it.name })
                assertEquals(listOf(2.hours, 160.minutes), ready.spots().map { it.drive })
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a removed spot goes at once and undo adds it again as it was`() =
        runTest(dispatcher) {
            twoSpots()
            val nordstrand =
                spots.spots
                    .first()
                    .value
                    .first { it.id == NORDSTRAND }
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitSettled()
                viewModel.onIntent(SpotsIntent.Remove(NORDSTRAND))
                assertEquals(listOf("Salt Lagoon"), awaitItem().spots().map { it.name })
                awaitState { it.inputs.removing.isEmpty() && it.spots().size == 1 }
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) { assertEquals(SpotsEffect.Removed(nordstrand), awaitItem()) }
            // Gone on the server too: a refresh does not bring it back.
            assertEquals(listOf("Salt Lagoon" to 160), savedSpots())

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                adds.hold()
                viewModel.onIntent(SpotsIntent.Undo(nordstrand))
                // Back in its place at once, before the server has answered.
                val back = awaitState { state -> state.spots().any { it.id == NORDSTRAND && it.restoring } }
                assertEquals(listOf("Nordstrand Bay", "Salt Lagoon"), back.spots().map { it.name })
                adds.awaitHeld()
                adds.release()
                awaitState { state -> state.inputs.restoring.isEmpty() && state.spots().size == 2 }
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(listOf("Nordstrand Bay" to 120, "Salt Lagoon" to 160), savedSpots())
            val again =
                spots.spots
                    .first()
                    .value
                    .first { it.name == "Nordstrand Bay" }
            assertEquals(nordstrand.copy(id = again.id), again)
        }

    @Test
    fun `an undo that cannot be saved takes the spot away again and says why`() =
        runTest(dispatcher) {
            twoSpots()
            val nordstrand =
                spots.spots
                    .first()
                    .value
                    .first { it.id == NORDSTRAND }
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitSettled()
                viewModel.onIntent(SpotsIntent.Remove(NORDSTRAND))
                awaitState { it.inputs.removing.isEmpty() && it.spots().size == 1 }
                server.networkMode = NetworkMode.OFFLINE
                viewModel.onIntent(SpotsIntent.Undo(nordstrand))
                awaitState { state -> state.spots().any { it.restoring } }
                awaitState { state -> state.inputs.restoring.isEmpty() && state.spots().size == 1 }
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) {
                assertIs<SpotsEffect.Removed>(awaitItem())
                assertEquals(SpotsEffect.SaveFailed(Res.string.error_network), awaitItem())
            }
        }

    @Test
    fun `a spot that cannot be removed comes back and the reason is said`() =
        runTest(dispatcher) {
            twoSpots()
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitSettled()
                server.networkMode = NetworkMode.OFFLINE
                viewModel.onIntent(SpotsIntent.Remove(NORDSTRAND))
                awaitState { it.spots().size == 1 }
                awaitState { it.spots().size == 2 }
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(
                timeout = TURBINE_TIMEOUT,
            ) { assertEquals(SpotsEffect.SaveFailed(Res.string.error_network), awaitItem()) }
        }

    @Test
    fun `opening a spot, adding one and changing one ask the app to navigate`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.onIntent(SpotsIntent.OpenSpot(NORDSTRAND))
            viewModel.onIntent(SpotsIntent.AddSpot)
            viewModel.onIntent(SpotsIntent.Change(saltLagoon))

            viewModel.effects.test(timeout = TURBINE_TIMEOUT) {
                assertEquals(SpotsEffect.OpenSpot(NORDSTRAND), awaitItem())
                assertEquals(SpotsEffect.AddSpot, awaitItem())
                assertEquals(SpotsEffect.Change(saltLagoon), awaitItem())
                expectNoEvents()
            }
        }

    @Test
    fun `sharing a spot offers the cached one once, and nothing for a spot that is gone`() =
        runTest(dispatcher) {
            twoSpots()
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitSettled()
                viewModel.onIntent(SpotsIntent.Share(SpotId("gone")))
                viewModel.onIntent(SpotsIntent.Share(saltLagoon))
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) {
                val shared = assertIs<SpotsEffect.Share>(awaitItem()).spot
                assertEquals("Salt Lagoon" to GeoPoint(53.0712, 8.2156), shared.name to shared.location)
                expectNoEvents()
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
                viewModel.onIntent(SpotsIntent.Refresh)
                assertEquals(Content.Empty, awaitState { it.content == Content.Empty }.content)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `the app graph creates the view model of the Spots tab`() =
        runTest(dispatcher) {
            val fromGraph = ViewModelProvider.create(viewModels, viewModelFactory { initializer { koin.get<SpotsViewModel>() } })

            assertIs<SpotsViewModel>(fromGraph[SpotsViewModel::class])
        }

    private fun SpotsState.spots(): List<MySpotUi> = (content as? Content.Ready)?.spots.orEmpty()

    /**
     * The list after the first refresh. The spots have to be the ones that refresh
     * cached, which is what dates them: the refresh can end before the tab has read what it wrote.
     */
    private suspend fun ReceiveTurbine<SpotsState>.awaitSettled(): SpotsState =
        awaitState { it.inputs.refresh.finished && !it.isRefreshing && it.inputs.cached?.updatedAt != null && it.content is Content.Ready }

    private suspend fun ReceiveTurbine<SpotsState>.awaitState(predicate: (SpotsState) -> Boolean): SpotsState {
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
