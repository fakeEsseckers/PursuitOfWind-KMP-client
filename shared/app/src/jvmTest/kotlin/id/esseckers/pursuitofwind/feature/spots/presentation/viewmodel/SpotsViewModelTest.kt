package id.esseckers.pursuitofwind.feature.spots.presentation.viewmodel

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import id.esseckers.pursuitofwind.app.di.followStorage
import id.esseckers.pursuitofwind.core.map.MapWindUi
import id.esseckers.pursuitofwind.core.resources.Res
import id.esseckers.pursuitofwind.core.resources.error_network
import id.esseckers.pursuitofwind.core.ui.Step
import id.esseckers.pursuitofwind.data.fake.ControllableClock
import id.esseckers.pursuitofwind.data.fake.FakePursuitOfWindServer
import id.esseckers.pursuitofwind.data.fake.NetworkMode
import id.esseckers.pursuitofwind.data.model.ForecastChoice
import id.esseckers.pursuitofwind.data.model.GeoPoint
import id.esseckers.pursuitofwind.data.repository.AccountRepository
import id.esseckers.pursuitofwind.data.repository.ForecastRepository
import id.esseckers.pursuitofwind.data.repository.ProfileRepository
import id.esseckers.pursuitofwind.data.repository.SpotRepository
import id.esseckers.pursuitofwind.engine.DecisionEngine
import id.esseckers.pursuitofwind.engine.model.ForecastHour
import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.feature.spotdetail.NORDSTRAND
import id.esseckers.pursuitofwind.feature.spotdetail.SATURDAY
import id.esseckers.pursuitofwind.feature.spotdetail.alex
import id.esseckers.pursuitofwind.feature.spotdetail.at
import id.esseckers.pursuitofwind.feature.spotdetail.nordstrand
import id.esseckers.pursuitofwind.feature.spots.domain.entity.RemovedSpot
import id.esseckers.pursuitofwind.feature.spots.domain.repository.SpotsRepository
import id.esseckers.pursuitofwind.feature.spots.presentation.model.MySpotUi
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsEffect
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsIntent
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState.Content
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsTab
import id.esseckers.pursuitofwind.testing.HeldRequests
import id.esseckers.pursuitofwind.testing.addSpot
import id.esseckers.pursuitofwind.testing.releaseMainDispatcher
import id.esseckers.pursuitofwind.testing.testGraph
import id.esseckers.pursuitofwind.testing.useMainDispatcher
import id.esseckers.pursuitofwind.testing.value
import io.ktor.client.engine.HttpClientEngine
import io.ktor.http.HttpMethod
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.koin.core.Koin
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The Spots tab's view model on the real data layer: the in-app fake backend over HTTP and in-memory Room. */
@OptIn(ExperimentalCoroutinesApi::class)
class SpotsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = ControllableClock(at(SATURDAY, 8))
    private val adds = HeldRequests { it.method == HttpMethod.Post && it.url.encodedPath == "/v1/spots" }
    private val spotSaves = HeldRequests { it.method == HttpMethod.Put && it.url.encodedPath.startsWith("/v1/spots/") }
    private val lists = HeldRequests { it.method == HttpMethod.Get && it.url.encodedPath == "/v1/spots" }
    private val graph =
        testGraph(
            clock,
            module { single<HttpClientEngine> { lists.engine(adds.engine(spotSaves.engine(get<FakePursuitOfWindServer>()))) } },
        )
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
        lists.release()
        adds.release()
        spotSaves.release()
        viewModels.clear()
        koin.close()
        releaseMainDispatcher()
    }

    private fun viewModel(): SpotsViewModel =
        ViewModelProvider.create(
            viewModels,
            viewModelFactory { initializer { SpotsViewModel(repository = koin.get(), clock = clock) } },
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
    fun `spots that were fetched before show without asking the server again`() =
        runTest(dispatcher) {
            twoSpots()
            spots.refresh().value()
            val before = lists.sent
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                assertEquals(listOf("Nordstrand Bay", "Salt Lagoon"), awaitState { it.content is Content.Ready }.spots().map { it.name })
                // A change goes through the whole tab after its start, so a refresh of its own would have been sent by now.
                viewModel.onIntent(SpotsIntent.ChangeDrive(saltLagoon, Step.UP))
                val saved = awaitState { state -> state.salt().drive == 175.minutes && !state.salt().saving }
                assertFalse(saved.inputs.refresh.refreshing || saved.inputs.refresh.finished)
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(before, lists.sent)
        }

    @Test
    fun `the tab starts with the spots the app read last`() =
        runTest(dispatcher) {
            twoSpots()
            spots.refresh().value()
            koin.followStorage(backgroundScope)
            awaitLatest { it != null }

            val first = viewModel().state.value
            assertEquals(SpotsTab.IN_FORECAST, first.tab)
            assertEquals(listOf("Nordstrand Bay", "Salt Lagoon"), first.spots().map { it.name })
        }

    @Test
    fun `the tab starts with all spots when the app knows that none is in the forecast`() =
        runTest(dispatcher) {
            twoSpots()
            listOf(NORDSTRAND, saltLagoon).forEach { spots.setInForecast(it, inForecast = false).value() }
            koin.followStorage(backgroundScope)
            awaitLatest { it?.leftOut?.size == 2 }

            val first = viewModel().state.value
            assertEquals(SpotsTab.ALL, first.tab)
            assertEquals(listOf("Nordstrand Bay", "Salt Lagoon"), first.spots().map { it.name })
        }

    @Test
    fun `what the app read last follows a change, a removal and the end of the account`() =
        runTest(dispatcher) {
            twoSpots()
            koin.followStorage(backgroundScope)
            awaitLatest { it?.spots?.value?.size == 2 }

            spots.change(saltLagoon) { it.copy(drive = 3.hours) }.value()
            awaitLatest { latest ->
                latest
                    ?.spots
                    ?.value
                    .orEmpty()
                    .any { it.id == saltLagoon && it.drive == 3.hours }
            }
            spots.remove(saltLagoon).value()
            awaitLatest { latest -> latest?.spots?.value?.map { it.id } == listOf(NORDSTRAND) }
            koin.get<AccountRepository>().deleteAccount().value()
            awaitLatest { latest -> latest?.spots?.value?.isEmpty() == true && latest.spots.updatedAt == null }
        }

    @Test
    fun `only a pull shows that the list is being fetched`() =
        runTest(dispatcher) {
            twoSpots()
            lists.hold()
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                // Never fetched on this phone, so the tab asks on its own, and says nothing about it.
                assertFalse(awaitState { it.inputs.refresh.refreshing && it.content is Content.Ready }.isRefreshing)
                lists.awaitHeld()
                viewModel.onIntent(SpotsIntent.Refresh)
                assertTrue(awaitItem().isRefreshing)
                lists.release()
                assertFalse(awaitState { it.inputs.refresh.finished }.isRefreshing)
                assertEquals(1, lists.sent)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `drive steps are saved as they are made and end at the last value`() =
        runTest(dispatcher) {
            twoSpots()
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitSettled()
                viewModel.onIntent(SpotsIntent.ChangeDrive(saltLagoon, Step.UP))
                viewModel.onIntent(SpotsIntent.ChangeDrive(saltLagoon, Step.UP))
                // Shown at once, before anything is saved.
                val shown = awaitState { state -> state.salt().drive == 190.minutes }
                assertEquals(true, shown.salt().saving)

                awaitState { state -> state.spots().none { it.saving } && state.salt().drive == 190.minutes }
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(listOf("Nordstrand Bay" to 120, "Salt Lagoon" to 190), savedSpots())
        }

    @Test
    fun `taps while a save is in flight go out together in one more request`() =
        runTest(dispatcher) {
            twoSpots()
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitSettled()
                spotSaves.hold()
                viewModel.onIntent(SpotsIntent.ChangeDrive(saltLagoon, Step.UP))
                spotSaves.awaitHeld()
                viewModel.onIntent(SpotsIntent.ChangeDrive(saltLagoon, Step.UP))
                viewModel.onIntent(SpotsIntent.ChangeDrive(saltLagoon, Step.UP))
                viewModel.onIntent(SpotsIntent.ChangeDrive(saltLagoon, Step.UP))
                spotSaves.release()

                val saved = awaitState { state -> !state.salt().saving }
                assertEquals(220.minutes, saved.salt().drive)
                assertEquals(2, spotSaves.sent)
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals("Salt Lagoon" to 220, savedSpots().last())
        }

    @Test
    fun `changes made just before the tab is left are all still saved`() =
        runTest(dispatcher) {
            twoSpots()
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitSettled()
                spotSaves.hold()
                viewModel.onIntent(SpotsIntent.ChangeDrive(saltLagoon, Step.UP))
                spotSaves.awaitHeld()
                // Waits for the held request, which is still running when the tab goes away.
                viewModel.onIntent(SpotsIntent.ChangeDrive(saltLagoon, Step.UP))
                cancelAndIgnoreRemainingEvents()
            }
            viewModels.clear()
            spotSaves.release()

            spots.spots.first { cached -> cached.value.any { it.id == saltLagoon && it.drive == 190.minutes } }
            assertEquals("Salt Lagoon" to 190, savedSpots().last())
        }

    @Test
    fun `a spot removed while its save is in flight stays removed and its unsent change is dropped`() =
        runTest(dispatcher) {
            twoSpots()
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitSettled()
                spotSaves.hold()
                viewModel.onIntent(SpotsIntent.ChangeDrive(saltLagoon, Step.UP))
                spotSaves.awaitHeld()
                // Waits behind the held save, and would fail with the spot gone if it were sent.
                viewModel.onIntent(SpotsIntent.ChangeDrive(saltLagoon, Step.UP))
                viewModel.onIntent(SpotsIntent.Remove(saltLagoon))
                assertEquals(listOf("Nordstrand Bay"), awaitState { it.spots().size == 1 }.spots().map { it.name })
                spotSaves.release()

                val removed = awaitState { it.inputs.removing.isEmpty() && it.inputs.saving.isEmpty() }
                assertEquals(listOf("Nordstrand Bay"), removed.spots().map { it.name })
                assertEquals(emptyMap(), removed.inputs.edits)
                assertEquals(1, spotSaves.sent)
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) {
                val removed = assertIs<SpotsEffect.Removed>(awaitItem()).removed.spot
                // As the rider saw it last, with the change that was not sent.
                assertEquals("Salt Lagoon" to 190.minutes, removed.name to removed.drive)
                expectNoEvents()
            }
            assertEquals(listOf("Nordstrand Bay" to 120), savedSpots())
        }

    @Test
    fun `a change that cannot be saved goes back to the cached value and says why`() =
        runTest(dispatcher) {
            twoSpots()
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitSettled()
                server.networkMode = NetworkMode.OFFLINE
                viewModel.onIntent(SpotsIntent.ChangeDrive(NORDSTRAND, Step.UP))
                awaitState { state -> state.spots().single { it.id == NORDSTRAND }.let { it.drive == 135.minutes && it.saving } }
                val reverted = awaitState { state -> state.spots().single { it.id == NORDSTRAND }.let { !it.saving } }
                assertEquals(2.hours, reverted.spots().single { it.id == NORDSTRAND }.drive)
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(
                timeout = TURBINE_TIMEOUT,
            ) { assertEquals(SpotsEffect.SaveFailed(Res.string.error_network), awaitItem()) }
            server.networkMode = NetworkMode.NORMAL
            assertEquals("Nordstrand Bay" to 120, savedSpots().first())
        }

    @Test
    fun `a spot leaves the forecast and comes back into it without a connection`() =
        runTest(dispatcher) {
            twoSpots()
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitSettled()
                server.networkMode = NetworkMode.OFFLINE
                viewModel.onIntent(SpotsIntent.SetInForecast(saltLagoon, inForecast = false))
                awaitState { state -> state.spots().map { it.id } == listOf(NORDSTRAND) }
                viewModel.onIntent(SpotsIntent.ShowTab(SpotsTab.ALL))
                assertFalse(awaitState { it.tab == SpotsTab.ALL }.salt().inForecast)
                viewModel.onIntent(SpotsIntent.SetInForecast(saltLagoon, inForecast = true))
                awaitState { it.salt().inForecast }
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a spot removed from outside the forecast stays outside it after undo`() =
        runTest(dispatcher) {
            twoSpots()
            spots.setInForecast(saltLagoon, inForecast = false).value()
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitSettled()
                viewModel.onIntent(SpotsIntent.ShowTab(SpotsTab.ALL))
                viewModel.onIntent(SpotsIntent.Remove(saltLagoon))
                awaitState { it.inputs.removing.isEmpty() && it.spots().size == 1 && it.tab == SpotsTab.ALL }
                val removed = assertIs<SpotsEffect.Removed>(viewModel.effects.first()).removed
                assertFalse(removed.inForecast)
                viewModel.onIntent(SpotsIntent.Undo(removed))
                awaitState { it.inputs.restoring.isEmpty() && it.spots().size == 2 }
                cancelAndIgnoreRemainingEvents()
            }
            val choice = spots.forecastChoice.first { it.leftOut.isNotEmpty() }
            assertEquals(listOf("Nordstrand Bay"), choice.inForecast.value.map { it.name })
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
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) {
                assertEquals(SpotsEffect.Removed(RemovedSpot(nordstrand, inForecast = true)), awaitItem())
            }
            // Gone on the server too: a refresh does not bring it back.
            assertEquals(listOf("Salt Lagoon" to 160), savedSpots())

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                adds.hold()
                viewModel.onIntent(SpotsIntent.Undo(RemovedSpot(nordstrand, inForecast = true)))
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
                viewModel.onIntent(SpotsIntent.Undo(RemovedSpot(nordstrand, inForecast = true)))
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
    fun `the way to a spot is asked of the app once and never for a spot that is gone`() =
        runTest(dispatcher) {
            twoSpots()
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitSettled()
                viewModel.onIntent(SpotsIntent.Route(SpotId("gone")))
                viewModel.onIntent(SpotsIntent.Route(saltLagoon))
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) {
                val destination = assertIs<SpotsEffect.OpenRoute>(awaitItem()).spot
                assertEquals(saltLagoon to GeoPoint(53.0712, 8.2156), destination.id to destination.location)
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
                // Not before the answer: until then the rider would read that they have no spots.
                assertFalse(awaitState { it.content == Content.Empty }.inputs.refresh.refreshing)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `the wind now shows on a spot with a cached forecast and follows the clock into the next hour`() =
        runTest(dispatcher) {
            twoSpots()
            koin.get<ProfileRepository>().save(alex()).value()
            spots.refresh().value()
            val forecasts = koin.get<ForecastRepository>()
            forecasts.refresh(saltLagoon).value()
            val hours = forecasts.forecast(saltLagoon).first().value

            viewModel().state.test(timeout = TURBINE_TIMEOUT) {
                val now = awaitState { state -> state.spots().any { it.wind != null } }
                clock.advanceBy(1.hours)
                val later = awaitState { it.spots().isNotEmpty() && it.salt().wind != now.salt().wind }

                assertEquals(windOf(hours[0]), now.salt().wind)
                assertEquals(windOf(hours[1]), later.salt().wind)
                assertEquals(listOf(null), now.spots().filter { it.id != saltLagoon }.map { it.wind }, "Only the lagoon has a forecast")
                cancelAndIgnoreRemainingEvents()
            }
        }

    /** What the spot's own screen shows for [hour]. */
    private fun windOf(hour: ForecastHour): MapWindUi {
        val wind = DecisionEngine.evaluateHour(hour, alex().rider, nordstrand().toSpotConfig()).wind
        return MapWindUi(from = wind.bearing, speed = wind.mean, unit = alex().windUnit)
    }

    @Test
    fun `the app graph creates the view model of the Spots tab`() =
        runTest(dispatcher) {
            val fromGraph = ViewModelProvider.create(viewModels, viewModelFactory { initializer { koin.get<SpotsViewModel>() } })

            assertIs<SpotsViewModel>(fromGraph[SpotsViewModel::class])
        }

    /** Waits in real time, as the storage works: [SpotsRepository.latest] is a value and not a flow. */
    private suspend fun awaitLatest(wanted: (ForecastChoice?) -> Boolean) {
        val repository = koin.get<SpotsRepository>()
        withContext(Dispatchers.Default) { withTimeout(TURBINE_TIMEOUT) { while (!wanted(repository.latest)) delay(10.milliseconds) } }
    }

    private fun SpotsState.salt(): MySpotUi = spots().single { it.id == saltLagoon }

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
