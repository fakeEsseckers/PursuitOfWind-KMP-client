package io.github.esseckers.pursuitofwind.feature.spots.presentation.viewmodel

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import io.github.esseckers.pursuitofwind.core.location.MyLocationIntent
import io.github.esseckers.pursuitofwind.core.location.MyLocationNotice
import io.github.esseckers.pursuitofwind.core.location.ScriptedPermission
import io.github.esseckers.pursuitofwind.core.map.CatalogView
import io.github.esseckers.pursuitofwind.core.map.MyPositionUi
import io.github.esseckers.pursuitofwind.core.platform.LocationPermission
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.error_network
import io.github.esseckers.pursuitofwind.core.ui.Step
import io.github.esseckers.pursuitofwind.data.fake.ControllableClock
import io.github.esseckers.pursuitofwind.data.fake.FakePursuitOfWindServer
import io.github.esseckers.pursuitofwind.data.fake.NetworkMode
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.data.repository.SpotRepository
import io.github.esseckers.pursuitofwind.engine.model.Bearing
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spotdetail.NORDSTRAND
import io.github.esseckers.pursuitofwind.feature.spotdetail.SATURDAY
import io.github.esseckers.pursuitofwind.feature.spotdetail.at
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.MySpotUi
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.RemovedSpot
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsEffect
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsIntent
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState.Content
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
import kotlinx.datetime.TimeZone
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
    private val spotSaves = HeldRequests { it.method == HttpMethod.Put && it.url.encodedPath.startsWith("/v1/me/spots/") }
    private val koin: Koin = testGraph(clock, module { single<HttpClientEngine> { spotSaves.engine(get<FakePursuitOfWindServer>()) } }).koin
    private val server get() = koin.get<FakePursuitOfWindServer>()
    private val spots get() = koin.get<SpotRepository>()
    private val viewModels = ViewModelStore()
    private val permission get() = koin.get<LocationPermission>() as ScriptedPermission
    private val saltLagoon = SpotId("salt-lagoon")

    @BeforeTest
    fun setMainDispatcher() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        // A test that failed while a request was held must not leave its save waiting.
        spotSaves.release()
        viewModels.clear()
        koin.close()
        releaseMainDispatcher()
    }

    private fun viewModel(): SpotsViewModel =
        ViewModelProvider.create(
            viewModels,
            viewModelFactory { initializer { SpotsViewModel(repository = koin.get(), myLocation = koin.get()) } },
        )[
            SpotsViewModel::class,
        ]

    private suspend fun following() {
        // The catalog is cached whole before the tab opens, so its first state has every spot and opening fetches nothing.
        spots.refreshCatalog().value()
        spots.follow(NORDSTRAND, 2.hours, favorite = true).value()
        spots.follow(saltLagoon, 160.minutes, favorite = false).value()
    }

    private suspend fun mySpots(): List<Triple<SpotId, Int, Boolean>> =
        spots.mySpots
            .first()
            .value
            .map { Triple(it.spot.id, it.drive.inWholeMinutes.toInt(), it.favorite) }

    @Test
    fun `the followed spots show by name after the first refresh`() =
        runTest(dispatcher) {
            following()

            viewModel().state.test(timeout = TURBINE_TIMEOUT) {
                val ready = awaitSettled()

                assertEquals(listOf("Nordstrand Bay", "Salt Lagoon"), ready.spots().map { it.name })
                assertEquals(listOf(true, false), ready.spots().map { it.favorite })
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `the map shows every spot of the catalog and the followed ones stand out`() =
        runTest(dispatcher) {
            following()

            viewModel().state.test(timeout = TURBINE_TIMEOUT) {
                // The followed spots are cached first; the rest of the catalog follows its own refresh.
                val ready =
                    awaitState {
                        it.map
                            ?.markers
                            .orEmpty()
                            .size > 2 && it.inputs.refresh.finished && !it.isRefreshing
                    }
                val catalog = spots.catalog.first().value

                val markers = checkNotNull(ready.map).markers
                assertEquals(CatalogView.MAP, ready.view)
                assertEquals(catalog.map { it.id }.toSet(), markers.map { it.id }.toSet())
                assertEquals(setOf(NORDSTRAND, saltLagoon), markers.filter { it.followed }.map { it.id }.toSet())
                assertEquals(true, catalog.size > 2)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `the rider switches between the map and the list and a base map that fails shows the list`() =
        runTest(dispatcher) {
            following()
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { it.map != null && it.inputs.refresh.finished && !it.isRefreshing }
                viewModel.onIntent(SpotsIntent.Show(CatalogView.LIST))
                assertEquals(CatalogView.LIST, awaitState { it.view == CatalogView.LIST }.view)
                viewModel.onIntent(SpotsIntent.Show(CatalogView.MAP))
                awaitState { it.view == CatalogView.MAP }
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a base map that did not load before a choice shows the list and a retry loads it again`() =
        runTest(dispatcher) {
            following()
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { it.map != null && it.inputs.refresh.finished && !it.isRefreshing }
                viewModel.onIntent(SpotsIntent.BaseMap(loaded = false))
                val failed = awaitState { it.baseMapFailed }
                assertEquals(CatalogView.LIST, failed.view)

                viewModel.onIntent(SpotsIntent.Show(CatalogView.MAP))
                viewModel.onIntent(SpotsIntent.RetryBaseMap)
                val retried = awaitState { it.map?.attempt == 1 }
                assertEquals(CatalogView.MAP, retried.view)
                assertEquals(false, retried.baseMapFailed)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a spot the rider does not follow is on the map and its tap opens its screen`() =
        runTest(dispatcher) {
            following()
            val viewModel = viewModel()
            val notFollowed = SpotId("lake-weiss")

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                val marker = checkNotNull(awaitSettled().map).markers.single { it.id == notFollowed }

                assertEquals(false, marker.followed)
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) {
                viewModel.onIntent(SpotsIntent.OpenSpot(notFollowed))

                assertEquals(SpotsEffect.OpenSpot(notFollowed), awaitItem())
            }
        }

    @Test
    fun `opening the tab does not fetch a catalog that is fresh and a pull does`() =
        runTest(dispatcher) {
            following()
            val fetchedAt = spots.catalog.first().updatedAt
            clock.advanceBy(2.minutes)
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitSettled()
                assertEquals(fetchedAt, spots.catalog.first().updatedAt)

                viewModel.onIntent(SpotsIntent.Refresh)
                awaitState { it.inputs.refresh.refreshing }
                awaitState { it.inputs.refresh.finished && !it.isRefreshing }
                assertEquals(fetchedAt?.plus(2.minutes), spots.catalog.first().updatedAt)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a spot the rider added is theirs to change and the others are not`() =
        runTest(dispatcher) {
            following()
            val mine = spots.addSpot("Sand Spit", GeoPoint(54.40, 8.60), Bearing(270.0), TimeZone.of("Europe/Berlin")).value()
            spots.follow(mine.id, 1.hours, favorite = true).value()

            viewModel().state.test(timeout = TURBINE_TIMEOUT) {
                val ready = awaitState { state -> state.spots().any { it.mine } && !state.isRefreshing }

                assertEquals(listOf("Sand Spit"), ready.spots().filter { it.mine }.map { it.name })
                assertEquals(3, ready.spots().size)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a favorite switch and drive steps are saved as they are made and end at the last value`() =
        runTest(dispatcher) {
            following()
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitSettled()
                viewModel.onIntent(SpotsIntent.ToggleFavorite(saltLagoon))
                viewModel.onIntent(SpotsIntent.ChangeDrive(saltLagoon, Step.UP))
                viewModel.onIntent(SpotsIntent.ChangeDrive(saltLagoon, Step.UP))
                // Shown at once, before anything is saved.
                val shown = awaitState { state -> state.spots().single { it.id == saltLagoon }.drive == 190.minutes }
                assertEquals(true, shown.spots().single { it.id == saltLagoon }.saving)

                val saved =
                    awaitState { state ->
                        state.spots().none { it.saving } &&
                            state.spots().single { it.id == saltLagoon }.drive == 190.minutes
                    }
                assertEquals(true, saved.spots().single { it.id == saltLagoon }.favorite)
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(listOf(Triple(NORDSTRAND, 120, true), Triple(saltLagoon, 190, true)), mySpots())
        }

    @Test
    fun `taps while a save is in flight go out together in one more request`() =
        runTest(dispatcher) {
            following()
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitSettled()
                val before = spotSaves.sent
                spotSaves.hold()
                viewModel.onIntent(SpotsIntent.ToggleFavorite(saltLagoon))
                spotSaves.awaitHeld()
                viewModel.onIntent(SpotsIntent.ChangeDrive(saltLagoon, Step.UP))
                viewModel.onIntent(SpotsIntent.ChangeDrive(saltLagoon, Step.UP))
                viewModel.onIntent(SpotsIntent.ToggleFavorite(saltLagoon))
                spotSaves.release()

                val saved = awaitState { state -> !state.salt().saving }
                assertEquals(190.minutes, saved.salt().drive)
                assertEquals(false, saved.salt().favorite)
                assertEquals(2, spotSaves.sent - before)
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(Triple(saltLagoon, 190, false), mySpots().last())
        }

    @Test
    fun `changes made just before the tab is left are all still saved`() =
        runTest(dispatcher) {
            following()
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitSettled()
                spotSaves.hold()
                viewModel.onIntent(SpotsIntent.ToggleFavorite(saltLagoon))
                spotSaves.awaitHeld()
                // Waits for the held request, which is still running when the tab goes away.
                viewModel.onIntent(SpotsIntent.ChangeDrive(saltLagoon, Step.UP))
                cancelAndIgnoreRemainingEvents()
            }
            viewModels.clear()
            spotSaves.release()

            spots.mySpots.first { cached -> cached.value.any { it.spot.id == saltLagoon && it.drive == 175.minutes } }
            assertEquals(Triple(saltLagoon, 175, true), mySpots().last())
        }

    @Test
    fun `a spot removed while its save is in flight stays removed and its unsent change is dropped`() =
        runTest(dispatcher) {
            following()
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitSettled()
                val before = spotSaves.sent
                spotSaves.hold()
                viewModel.onIntent(SpotsIntent.ToggleFavorite(saltLagoon))
                spotSaves.awaitHeld()
                // Waits behind the held save, and would follow the spot again after the removal if it were sent.
                viewModel.onIntent(SpotsIntent.ChangeDrive(saltLagoon, Step.UP))
                viewModel.onIntent(SpotsIntent.Remove(saltLagoon))
                assertEquals(listOf("Nordstrand Bay"), awaitState { it.spots().size == 1 }.spots().map { it.name })
                spotSaves.release()

                val removed = awaitState { it.inputs.removing.isEmpty() && it.inputs.saving.isEmpty() }
                assertEquals(listOf("Nordstrand Bay"), removed.spots().map { it.name })
                assertEquals(emptyMap(), removed.inputs.edits)
                assertEquals(1, spotSaves.sent - before)
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) {
                assertEquals(
                    SpotsEffect.Removed(RemovedSpot(saltLagoon, "Salt Lagoon", 175.minutes, favorite = true)),
                    awaitItem(),
                )
            }
            assertEquals(listOf(NORDSTRAND), mySpots().map { it.first })
        }

    @Test
    fun `undo leaves alone a spot that was followed again meanwhile`() =
        runTest(dispatcher) {
            following()
            val viewModel = viewModel()
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitSettled()
                viewModel.onIntent(SpotsIntent.Remove(saltLagoon))
                awaitState { it.inputs.removing.isEmpty() && it.spots().size == 1 }
                cancelAndIgnoreRemainingEvents()
            }
            // Posted together with the end of the removal, which the state above already shows.
            val removed = assertIs<SpotsEffect.Removed>(viewModel.effects.first()).spot

            // The rider picks it again in the spot picker, with a new drive, and only then taps the old "Undo".
            spots.follow(saltLagoon, 45.minutes, favorite = true).value()
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { state -> state.spots().any { it.id == saltLagoon } }
                val before = spotSaves.sent
                viewModel.onIntent(SpotsIntent.Undo(removed))
                // Saved after the undo, so once it is saved the undo is done.
                viewModel.onIntent(SpotsIntent.ToggleFavorite(saltLagoon))
                awaitState { state -> state.spots().singleOrNull { it.id == saltLagoon }?.let { !it.saving && !it.favorite } == true }
                assertEquals(1, spotSaves.sent - before)
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(Triple(saltLagoon, 45, false), mySpots().last())
        }

    @Test
    fun `a change that cannot be saved goes back to the cached value and says why`() =
        runTest(dispatcher) {
            following()
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitSettled()
                server.networkMode = NetworkMode.OFFLINE
                viewModel.onIntent(SpotsIntent.ToggleFavorite(NORDSTRAND))
                awaitState { state -> state.spots().single { it.id == NORDSTRAND }.let { !it.favorite && it.saving } }
                val reverted = awaitState { state -> state.spots().single { it.id == NORDSTRAND }.let { it.favorite && !it.saving } }
                assertEquals(2.hours, reverted.spots().single { it.id == NORDSTRAND }.drive)
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(
                timeout = TURBINE_TIMEOUT,
            ) { assertEquals(SpotsEffect.SaveFailed(Res.string.error_network), awaitItem()) }
            assertEquals(Triple(NORDSTRAND, 120, true), mySpots().first())
        }

    @Test
    fun `a removed spot goes at once and undo brings it back as it was`() =
        runTest(dispatcher) {
            following()
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitSettled()
                viewModel.onIntent(SpotsIntent.Remove(NORDSTRAND))
                assertEquals(listOf("Salt Lagoon"), awaitItem().spots().map { it.name })
                awaitState { it.inputs.removing.isEmpty() && it.spots().size == 1 }
                cancelAndIgnoreRemainingEvents()
            }
            val removed = RemovedSpot(NORDSTRAND, "Nordstrand Bay", 2.hours, favorite = true)
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) { assertEquals(SpotsEffect.Removed(removed), awaitItem()) }
            assertEquals(listOf(saltLagoon), mySpots().map { it.first })

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                spotSaves.hold()
                viewModel.onIntent(SpotsIntent.Undo(removed))
                // Back in its place at once, before the server has answered.
                val back = awaitState { state -> state.spots().any { it.id == NORDSTRAND && it.restoring } }
                assertEquals(listOf("Nordstrand Bay", "Salt Lagoon"), back.spots().map { it.name })
                spotSaves.awaitHeld()
                spotSaves.release()
                awaitState { state -> state.spots().size == 2 && state.spots().none { it.restoring } }
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(listOf(Triple(NORDSTRAND, 120, true), Triple(saltLagoon, 160, false)), mySpots())
        }

    @Test
    fun `an undo that cannot be saved takes the spot away again and says why`() =
        runTest(dispatcher) {
            following()
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitSettled()
                viewModel.onIntent(SpotsIntent.Remove(NORDSTRAND))
                awaitState { it.inputs.removing.isEmpty() && it.spots().size == 1 }
                server.networkMode = NetworkMode.OFFLINE
                viewModel.onIntent(SpotsIntent.Undo(RemovedSpot(NORDSTRAND, "Nordstrand Bay", 2.hours, favorite = true)))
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
            following()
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
    fun `opening a spot, adding spots and changing one on the map ask the app to navigate`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.onIntent(SpotsIntent.OpenSpot(NORDSTRAND))
            viewModel.onIntent(SpotsIntent.AddSpots)
            viewModel.onIntent(SpotsIntent.ChangeOnMap(saltLagoon))

            viewModel.effects.test(timeout = TURBINE_TIMEOUT) {
                assertEquals(SpotsEffect.OpenSpot(NORDSTRAND), awaitItem())
                assertEquals(SpotsEffect.AddSpots, awaitItem())
                assertEquals(SpotsEffect.ChangeOnMap(saltLagoon), awaitItem())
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

    private fun SpotsState.salt(): MySpotUi = spots().single { it.id == saltLagoon }

    @Test
    fun `a map that opens with the position allowed shows the rider and goes to them`() =
        runTest(dispatcher) {
            permission.allowed = true

            val viewModel = viewModel()
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                val located = awaitState { it.map?.position == MyPositionUi(shown = true, centering = true) }

                assertEquals(null, located.locationNotice)
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(0, permission.requests)
        }

    @Test
    fun `a map that opens before the rider was ever asked asks and goes to them when they allow it`() =
        runTest(dispatcher) {
            permission.answer = true

            val viewModel = viewModel()
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { it.map?.position == MyPositionUi(shown = true, centering = true) }
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(1, permission.requests)
        }

    @Test
    fun `a map that opens after a refusal opens as it always did and never asks again`() =
        runTest(dispatcher) {
            permission.answer = false
            val first = viewModel()
            first.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { it.inputs.location.opened }
                cancelAndIgnoreRemainingEvents()
            }
            viewModels.clear()

            val second = viewModel()
            second.state.test(timeout = TURBINE_TIMEOUT) {
                val opened = awaitState { it.inputs.location.opened && it.map != null }

                assertEquals(MyPositionUi(), opened.map?.position)
                assertEquals(null, opened.locationNotice)
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(1, permission.requests)
        }

    @Test
    fun `the button asks the rider and goes to them when they allow it`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { it.inputs.location.opened }
                permission.answer = true
                viewModel.onIntent(SpotsIntent.Location(MyLocationIntent.Tap))
                val tapped = awaitState { it.map?.position == MyPositionUi(shown = true, centering = true, byRider = true) }
                assertEquals(null, tapped.locationNotice)

                viewModel.onIntent(SpotsIntent.Location(MyLocationIntent.Centered(found = true)))
                awaitState { it.map?.position == MyPositionUi(shown = true, centering = false) }
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a refusal after the button says the position is off and the settings button opens the settings`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { it.inputs.location.opened && it.map != null }
                viewModel.onIntent(SpotsIntent.Location(MyLocationIntent.Tap))
                val refused = awaitState { it.locationNotice == MyLocationNotice.PERMISSION_OFF }
                assertEquals(MyPositionUi(), refused.map?.position)

                viewModel.onIntent(SpotsIntent.Location(MyLocationIntent.OpenSettings))
                awaitState { it.locationNotice == null }
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(1, permission.settingsOpened)
        }

    @Test
    fun `the button with no position says so and moves nothing`() =
        runTest(dispatcher) {
            permission.allowed = true
            val viewModel = viewModel()
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { it.map?.position?.centering == true }
                viewModel.onIntent(SpotsIntent.Location(MyLocationIntent.Centered(found = true)))
                awaitState { it.map?.position?.centering == false }

                viewModel.onIntent(SpotsIntent.Location(MyLocationIntent.Tap))
                awaitState { it.map?.position?.centering == true }
                viewModel.onIntent(SpotsIntent.Location(MyLocationIntent.Centered(found = false)))
                val none = awaitState { it.locationNotice == MyLocationNotice.NO_POSITION }

                assertEquals(MyPositionUi(shown = true, centering = false), none.map?.position)
                viewModel.onIntent(SpotsIntent.Location(MyLocationIntent.DismissNotice))
                awaitState { it.locationNotice == null }
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a rider with no spot sees the catalog on the map, can switch to the empty list, and the question comes with the map`() =
        runTest(dispatcher) {
            permission.answer = true
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                val onMap = awaitState { it.content == Content.Empty && it.showsMap && it.inputs.refresh.finished && !it.isRefreshing }
                val catalog = spots.catalog.first().value

                assertEquals(CatalogView.MAP, onMap.view)
                assertEquals(catalog.map { it.id }.toSet(), checkNotNull(onMap.map).markers.map { it.id }.toSet())
                assertEquals(true, onMap.map.markers.none { it.followed })
                assertEquals(true, onMap.showSwitch)
                awaitState { it.inputs.location.opened }

                viewModel.onIntent(SpotsIntent.Show(CatalogView.LIST))
                val list = awaitState { it.view == CatalogView.LIST }
                assertEquals(Content.Empty, list.content)
                assertEquals(true, list.showSwitch)
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(1, permission.requests)
        }

    @Test
    fun `a rider with no spot who has no base map gets the empty list`() =
        runTest(dispatcher) {
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { it.showsMap }
                viewModel.onIntent(SpotsIntent.BaseMap(loaded = false))
                val list = awaitState { it.view == CatalogView.LIST }
                assertEquals(Content.Empty, list.content)
                assertEquals(true, list.baseMapFailed)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `the question waits while the map is not showing and comes up when the rider switches to it`() =
        runTest(dispatcher) {
            permission.answer = true
            val viewModel = viewModel()
            viewModel.onIntent(SpotsIntent.Show(CatalogView.LIST))
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { it.map != null && it.view == CatalogView.LIST }
                assertEquals(0, permission.requests)

                viewModel.onIntent(SpotsIntent.Show(CatalogView.MAP))
                awaitState { it.inputs.location.opened && it.map?.position?.shown == true }
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(1, permission.requests)
        }

    @Test
    fun `coming back from the settings with the position allowed shows the rider and clears the refusal`() =
        runTest(dispatcher) {
            permission.answer = false
            val viewModel = viewModel()
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { it.inputs.location.opened }
                viewModel.onIntent(SpotsIntent.Location(MyLocationIntent.Tap))
                awaitState { it.locationNotice == MyLocationNotice.PERMISSION_OFF }

                permission.allowed = true
                viewModel.onIntent(SpotsIntent.Location(MyLocationIntent.Resumed))
                val back = awaitState { it.locationNotice == null && it.map?.position?.shown == true }

                assertEquals(MyPositionUi(shown = true, centering = false), back.map?.position)
                cancelAndIgnoreRemainingEvents()
            }
        }

    /**
     * The list after the first refresh, with nothing waiting to be saved, and the map made from the catalog the test
     * cached first: no state from before it is left in the queue to be taken for a later one. The followed spots have to
     * be the ones that refresh cached, which is what dates them. The refresh can end before the tab has read what it
     * wrote; the state it ends in is then followed by one with the date, and a later wait for a spot that is not being
     * saved takes that one, from before the test's taps. The write reaches the tab as several readings in no fixed order
     * (the rows, their date and the catalog are queries of their own), but only the date changes a value: every other
     * reading makes a state equal to the one before it, which the state flow does not emit.
     */
    private suspend fun ReceiveTurbine<SpotsState>.awaitSettled(): SpotsState =
        awaitState {
            val refreshed = it.inputs.refresh.finished && !it.isRefreshing && it.inputs.cached?.updatedAt != null
            val markers = it.map?.markers.orEmpty()
            refreshed && it.inputs.location.opened && it.content is Content.Ready && markers.size > 2
        }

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
