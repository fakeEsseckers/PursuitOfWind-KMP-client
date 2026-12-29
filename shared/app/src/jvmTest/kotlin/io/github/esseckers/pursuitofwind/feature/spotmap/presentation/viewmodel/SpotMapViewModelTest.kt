package io.github.esseckers.pursuitofwind.feature.spotmap.presentation.viewmodel

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.cash.turbine.Event
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import io.github.esseckers.pursuitofwind.core.location.MyLocationIntent
import io.github.esseckers.pursuitofwind.core.location.MyLocationNotice
import io.github.esseckers.pursuitofwind.core.location.ScriptedPermission
import io.github.esseckers.pursuitofwind.core.map.MapCameraUi
import io.github.esseckers.pursuitofwind.core.map.MyPositionUi
import io.github.esseckers.pursuitofwind.core.platform.ClipboardReader
import io.github.esseckers.pursuitofwind.core.platform.LocationPermission
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.error_network
import io.github.esseckers.pursuitofwind.core.ui.Compass
import io.github.esseckers.pursuitofwind.core.ui.Step
import io.github.esseckers.pursuitofwind.data.fake.ControllableClock
import io.github.esseckers.pursuitofwind.data.fake.FakePursuitOfWindServer
import io.github.esseckers.pursuitofwind.data.fake.NetworkMode
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.data.repository.ProfileRepository
import io.github.esseckers.pursuitofwind.data.repository.SpotRepository
import io.github.esseckers.pursuitofwind.engine.model.Bearing
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spotdetail.SATURDAY
import io.github.esseckers.pursuitofwind.feature.spotdetail.alex
import io.github.esseckers.pursuitofwind.feature.spotdetail.at
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.PlaceProblem
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.PlaceSource
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapEffect
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapIntent
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapPanel
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapState
import io.github.esseckers.pursuitofwind.testing.HeldRequests
import io.github.esseckers.pursuitofwind.testing.ScriptedClipboard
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
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import org.koin.core.Koin
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The map of spots' view model on the real data layer: the in-app fake backend over HTTP and in-memory Room. */
@OptIn(ExperimentalCoroutinesApi::class)
class SpotMapViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = ControllableClock(at(SATURDAY, 8))
    private val changes = HeldRequests { it.method == HttpMethod.Put && it.url.encodedPath.startsWith("/v1/spots/") }
    private val adds = HeldRequests { it.method == HttpMethod.Post && it.url.encodedPath == "/v1/spots" }
    private val graph =
        testGraph(clock, module { single<HttpClientEngine> { adds.engine(changes.engine(get<FakePursuitOfWindServer>())) } })
    private val koin: Koin = graph.koin
    private val server get() = koin.get<FakePursuitOfWindServer>()
    private val spots get() = koin.get<SpotRepository>()
    private val viewModels = ViewModelStore()
    private val clipboard get() = koin.get<ClipboardReader>() as ScriptedClipboard
    private val permission get() = koin.get<LocationPermission>() as ScriptedPermission

    /** A beach with no spot within kilometres, and the water about 200 m west of it. */
    private val beach = GeoPoint(54.40, 8.60)
    private val westOfBeach = GeoPoint(54.40, 8.597)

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
        editing: SpotId? = null,
        showing: SpotId? = null,
        settingUp: Boolean = false,
    ): SpotMapViewModel =
        ViewModelProvider.create(
            viewModels,
            viewModelFactory {
                initializer {
                    SpotMapViewModel(
                        repository = koin.get(),
                        deviceZone = TimeZone.of("Europe/Berlin"),
                        editing = editing,
                        showing = showing,
                        settingUp = settingUp,
                        myLocation = koin.get(),
                        clipboard = koin.get(),
                    )
                }
            },
        )[SpotMapViewModel::class]

    /** What the server has, not only this device's cache. */
    private suspend fun savedSpots(): List<Spot> {
        spots.refresh().value()
        return spots.spots.first().value
    }

    @Test
    fun `a spot placed on the map is added with its drive`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitLoaded()
                viewModel.placeOnBeach()
                viewModel.onIntent(SpotMapIntent.Rename("  Sand Spit "))
                viewModel.onIntent(SpotMapIntent.ChangeDrive(Step.UP))
                viewModel.onIntent(SpotMapIntent.Save)
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) { assertEquals(SpotMapEffect.Added, awaitItem()) }

            val added = savedSpots().single()
            assertEquals("Sand Spit", added.name)
            assertEquals(beach, added.location)
            assertTrue(abs(added.water.degrees - 270.0) < 1.0, "water at ${added.water.degrees}°")
            assertEquals(TimeZone.of("Europe/Berlin"), added.timeZone)
            assertEquals(75.minutes, added.drive)
            assertEquals(1, adds.sent)
        }

    @Test
    fun `at the end of onboarding the map waits for the first spot and closes once it is added`() =
        runTest(dispatcher) {
            val viewModel = viewModel(settingUp = true)
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitLoaded()
                viewModel.effects.test { expectNoEvents() }
                viewModel.placeOnBeach()
                viewModel.onIntent(SpotMapIntent.Rename("Sand Spit"))
                viewModel.onIntent(SpotMapIntent.Save)
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) { assertEquals(SpotMapEffect.Added, awaitItem()) }
        }

    @Test
    fun `at the end of onboarding a rider who has a spot after all need not add another`() =
        runTest(dispatcher) {
            graph.addSpot()
            val viewModel = viewModel(settingUp = true)
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitLoaded(count = 1)
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) { assertEquals(SpotMapEffect.Finished, awaitItem()) }

            assertEquals(1, savedSpots().size)
        }

    @Test
    fun `a spot that comes in after the rider began to add one leaves the map open`() =
        runTest(dispatcher) {
            val viewModel = viewModel(settingUp = true)
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitLoaded()
                viewModel.onIntent(SpotMapIntent.PlaceHere(beach))
                graph.addSpot()
                awaitLoaded(count = 1)
                viewModel.effects.test { expectNoEvents() }
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `at the end of onboarding a rider whose new pin is a spot they have after all is done`() =
        runTest(dispatcher) {
            val viewModel = viewModel(settingUp = true)
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitLoaded()
                viewModel.onIntent(SpotMapIntent.PlaceHere(beach))
                graph.addSpot("Sand Spit", 1.hours, beach)
                awaitLoaded(count = 1)
                viewModel.onIntent(SpotMapIntent.UseNearby)
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) { assertEquals(SpotMapEffect.Finished, awaitItem()) }

            assertEquals(listOf("Sand Spit"), savedSpots().map { it.name })
        }

    @Test
    fun `a rider who drives at most half an hour adds a placed spot at that drive`() =
        runTest(dispatcher) {
            koin.get<ProfileRepository>().save(alex().let { it.copy(own = it.own.copy(maxDrive = 30.minutes)) }).value()
            val adding = viewModel()
            adding.state.test(timeout = TURBINE_TIMEOUT) {
                awaitLoaded()
                adding.placeOnBeach()
                adding.onIntent(SpotMapIntent.Rename("Sand Spit"))
                adding.onIntent(SpotMapIntent.Save)
                cancelAndIgnoreRemainingEvents()
            }
            adding.effects.test(timeout = TURBINE_TIMEOUT) { assertEquals(SpotMapEffect.Added, awaitItem()) }

            assertEquals(listOf("Sand Spit" to 30.minutes), savedSpots().map { it.name to it.drive })
        }

    @Test
    fun `a spot opens to be changed and keeps its id`() =
        runTest(dispatcher) {
            val mine = graph.addSpot("Sand Spit", 1.hours, beach)
            val moved = GeoPoint(54.41, 8.60)
            val viewModel = viewModel(editing = mine.id)
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                val details = awaitState { it.panel is SpotMapPanel.Details }.panel as SpotMapPanel.Details
                assertEquals("Sand Spit", details.name)
                viewModel.onIntent(SpotMapIntent.MovePlace)
                viewModel.onIntent(SpotMapIntent.PlaceHere(moved))
                // The water is to the north now.
                viewModel.onIntent(SpotMapIntent.TapWater(GeoPoint(54.412, 8.60)))
                viewModel.onIntent(SpotMapIntent.Next)
                viewModel.onIntent(SpotMapIntent.Rename("North Spit"))
                viewModel.onIntent(SpotMapIntent.Save)
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) { assertEquals(SpotMapEffect.Finished, awaitItem()) }

            val changed = savedSpots().single()
            assertEquals(mine.id, changed.id)
            assertEquals("North Spit", changed.name)
            assertEquals(moved, changed.location)
            assertTrue(abs(changed.water.degrees) < 1.0 || abs(changed.water.degrees - 360.0) < 1.0, "water at ${changed.water.degrees}°")
            assertEquals(1.hours, changed.drive)
        }

    @Test
    fun `changing only the drive leaves the rest of the spot as it was`() =
        runTest(dispatcher) {
            val mine = graph.addSpot("Sand Spit", 1.hours, beach)
            val viewModel = viewModel(editing = mine.id)
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                val details = awaitState { it.panel is SpotMapPanel.Details }.panel as SpotMapPanel.Details
                assertEquals(60, details.drive.value)
                viewModel.onIntent(SpotMapIntent.ChangeDrive(Step.UP))
                viewModel.onIntent(SpotMapIntent.Save)
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) { assertEquals(SpotMapEffect.Finished, awaitItem()) }

            assertEquals(listOf(mine.copy(drive = 75.minutes)), savedSpots())
        }

    @Test
    fun `changing the name and the drive saves both in one request`() =
        runTest(dispatcher) {
            val mine = graph.addSpot("Sand Spit", 1.hours, beach)
            val viewModel = viewModel(editing = mine.id)
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { it.panel is SpotMapPanel.Details }
                viewModel.onIntent(SpotMapIntent.Rename("North Spit"))
                viewModel.onIntent(SpotMapIntent.ChangeDrive(Step.DOWN))
                viewModel.onIntent(SpotMapIntent.Save)
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) { assertEquals(SpotMapEffect.Finished, awaitItem()) }

            assertEquals(1, changes.sent)
            assertEquals(listOf("North Spit" to 45.minutes), savedSpots().map { it.name to it.drive })
        }

    @Test
    fun `a drive saved elsewhere while the form is open shows on it and a save that did not move it keeps it`() =
        runTest(dispatcher) {
            val mine = graph.addSpot("Sand Spit", 1.hours, beach)
            val viewModel = viewModel(editing = mine.id)
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                val opened = awaitState { it.panel is SpotMapPanel.Details }.panel as SpotMapPanel.Details
                assertEquals(60, opened.drive.value)
                // As a change made on another phone that arrives while the form is open.
                spots.change(mine.id) { it.copy(drive = 90.minutes) }.value()
                awaitState { (it.panel as? SpotMapPanel.Details)?.drive?.value == 90 }
                viewModel.onIntent(SpotMapIntent.Rename("North Spit"))
                viewModel.onIntent(SpotMapIntent.Save)
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) { assertEquals(SpotMapEffect.Finished, awaitItem()) }

            assertEquals(listOf("North Spit" to 90.minutes), savedSpots().map { it.name to it.drive })
        }

    @Test
    fun `a change that failed to save leaves the form open with the error and the next save completes it`() =
        runTest(dispatcher) {
            val mine = graph.addSpot("Sand Spit", 1.hours, beach)
            val viewModel = viewModel(editing = mine.id)
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { it.panel is SpotMapPanel.Details }
                viewModel.onIntent(SpotMapIntent.Rename("North Spit"))
                viewModel.onIntent(SpotMapIntent.ChangeDrive(Step.UP))
                changes.hold()
                viewModel.onIntent(SpotMapIntent.Save)
                changes.awaitHeld()
                server.networkMode = NetworkMode.OFFLINE
                changes.release()

                val failed = awaitState { it.panel.let { panel -> panel is SpotMapPanel.Details && panel.error != null } }
                val panel = failed.panel as SpotMapPanel.Details
                assertEquals(Res.string.error_network, panel.error)
                assertEquals("North Spit", panel.name)
                assertEquals(75, panel.drive.value)
                assertTrue(panel.canSave)

                server.networkMode = NetworkMode.NORMAL
                viewModel.onIntent(SpotMapIntent.Save)
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) { assertEquals(SpotMapEffect.Finished, awaitItem()) }

            assertEquals(listOf("North Spit" to 75.minutes), savedSpots().map { it.name to it.drive })
        }

    @Test
    fun `a new spot that could not be saved stays on the map and the retry adds it once`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitLoaded()
                viewModel.placeOnBeach()
                viewModel.onIntent(SpotMapIntent.Rename("Sand Spit"))
                server.networkMode = NetworkMode.OFFLINE
                viewModel.onIntent(SpotMapIntent.Save)

                val failed = awaitState { it.panel.let { panel -> panel is SpotMapPanel.Details && panel.error != null } }
                val panel = failed.panel as SpotMapPanel.Details
                assertEquals("Sand Spit", panel.name)
                assertEquals(Res.string.error_network, panel.error)
                assertTrue(panel.canSave)

                server.networkMode = NetworkMode.NORMAL
                viewModel.onIntent(SpotMapIntent.Save)
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) {
                assertEquals(SpotMapEffect.Added, awaitItem())
                expectNoEvents()
            }

            assertEquals(listOf("Sand Spit"), savedSpots().map { it.name })
        }

    @Test
    fun `a spot without water or a name is not sent`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitLoaded()
                viewModel.onIntent(SpotMapIntent.PlaceHere(beach))
                viewModel.onIntent(SpotMapIntent.Rename("Sand Spit"))
                viewModel.onIntent(SpotMapIntent.Save)
                viewModel.onIntent(SpotMapIntent.TapWater(westOfBeach))
                viewModel.onIntent(SpotMapIntent.Next)
                viewModel.onIntent(SpotMapIntent.Rename(" "))
                viewModel.onIntent(SpotMapIntent.Save)
                advanceUntilIdle()

                // A save starts with a state that says so, before any request.
                assertTrue(cancelAndConsumeRemainingEvents().none { (it as? Event.Item)?.value?.inputs?.saving == true })
            }

            assertEquals(0, adds.sent)
        }

    @Test
    fun `a refresh loads the base map again when it did not load`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitLoaded()
                viewModel.onIntent(SpotMapIntent.BaseMap(loaded = false))
                assertTrue(awaitState { it.baseMapFailed }.baseMapFailed)
                viewModel.onIntent(SpotMapIntent.Refresh)

                assertEquals(1, awaitState { !it.baseMapFailed }.map?.attempt)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `the app graph creates the view model, with a spot to change or without one`() =
        runTest(dispatcher) {
            val adding =
                ViewModelProvider.create(
                    viewModels,
                    viewModelFactory { initializer { koin.get<SpotMapViewModel> { parametersOf(null, null, false) } } },
                )
            val changing = ViewModelStore()
            val editing =
                ViewModelProvider.create(
                    changing,
                    viewModelFactory { initializer { koin.get<SpotMapViewModel> { parametersOf(SpotId("dune-point"), null, false) } } },
                )

            assertEquals(
                null,
                adding[SpotMapViewModel::class]
                    .state.value.inputs.editing,
            )
            assertEquals(
                SpotId("dune-point"),
                editing[SpotMapViewModel::class]
                    .state.value.inputs.editing,
            )
            changing.clear()
        }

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
                viewModel.onIntent(SpotMapIntent.Location(MyLocationIntent.Tap))
                val tapped = awaitState { it.map?.position == MyPositionUi(shown = true, centering = true, byRider = true) }
                assertEquals(null, tapped.locationNotice)

                viewModel.onIntent(SpotMapIntent.Location(MyLocationIntent.Centered(found = true)))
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
                viewModel.onIntent(SpotMapIntent.Location(MyLocationIntent.Tap))
                val refused = awaitState { it.locationNotice == MyLocationNotice.PERMISSION_OFF }
                assertEquals(MyPositionUi(), refused.map?.position)

                viewModel.onIntent(SpotMapIntent.Location(MyLocationIntent.OpenSettings))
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
                viewModel.onIntent(SpotMapIntent.Location(MyLocationIntent.Centered(found = true)))
                awaitState { it.map?.position?.centering == false }

                viewModel.onIntent(SpotMapIntent.Location(MyLocationIntent.Tap))
                awaitState { it.map?.position?.centering == true }
                viewModel.onIntent(SpotMapIntent.Location(MyLocationIntent.Centered(found = false)))
                val none = awaitState { it.locationNotice == MyLocationNotice.NO_POSITION }

                assertEquals(MyPositionUi(shown = true, centering = false), none.map?.position)
                viewModel.onIntent(SpotMapIntent.Location(MyLocationIntent.DismissNotice))
                awaitState { it.locationNotice == null }
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a map opened to change a spot opens on it and asks nothing`() =
        runTest(dispatcher) {
            permission.allowed = true
            val viewModel = viewModel(editing = graph.addSpot().id)
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                val opened = awaitState { it.map != null && it.inputs.refresh.finished }

                assertEquals(MyPositionUi(), opened.map?.position)
                assertEquals(false, opened.inputs.location.opened)
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(0, permission.requests)
        }

    @Test
    fun `a map opened on a spot opens on it, chosen, and asks nothing about the location`() =
        runTest(dispatcher) {
            permission.allowed = true
            val spot = graph.addSpot()
            val viewModel = viewModel(showing = spot.id)
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                val opened = awaitLoaded(count = 1)

                assertEquals(spot.id, opened.inputs.selected)
                assertEquals(MapCameraUi(spot.location, MapCameraUi.SPOT_ZOOM), opened.map?.start)
                assertEquals(
                    listOf(spot.id),
                    opened.map
                        ?.markers
                        ?.filter { it.selected }
                        ?.map { it.id },
                )
                assertEquals(spot.name, assertIs<SpotMapPanel.Selected>(opened.panel).name)
                assertEquals(MyPositionUi(), opened.map?.position)
                assertEquals(false, opened.inputs.location.opened)
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(0, permission.requests)
        }

    @Test
    fun `the button still works on a map opened on a spot`() =
        runTest(dispatcher) {
            val viewModel = viewModel(showing = graph.addSpot().id)
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitLoaded(count = 1)
                permission.answer = true
                viewModel.onIntent(SpotMapIntent.Location(MyLocationIntent.Tap))

                awaitState { it.map?.position == MyPositionUi(shown = true, centering = true, byRider = true) }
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
                viewModel.onIntent(SpotMapIntent.Location(MyLocationIntent.Tap))
                awaitState { it.locationNotice == MyLocationNotice.PERMISSION_OFF }

                permission.allowed = true
                viewModel.onIntent(SpotMapIntent.Location(MyLocationIntent.Resumed))
                val back = awaitState { it.locationNotice == null && it.map?.position?.shown == true }

                assertEquals(MyPositionUi(shown = true, centering = false), back.map?.position)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `a spot is added from the coordinates the rider copied`() =
        runTest(dispatcher) {
            clipboard.copied = "Sand Spit is here:\nhttps://maps.example.com/?q=54.40,8.60"
            val viewModel = viewModel()
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitLoaded()
                viewModel.onIntent(SpotMapIntent.ChooseSource(PlaceSource.COORDINATES))
                viewModel.onIntent(SpotMapIntent.PastePlace)
                viewModel.onIntent(SpotMapIntent.Next)
                viewModel.onIntent(SpotMapIntent.ChooseWater(Compass.W))
                viewModel.onIntent(SpotMapIntent.Next)
                viewModel.onIntent(SpotMapIntent.Rename("Sand Spit"))
                viewModel.onIntent(SpotMapIntent.Save)
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) { assertEquals(SpotMapEffect.Added, awaitItem()) }

            val added = savedSpots().single()
            assertEquals(beach, added.location)
            assertEquals(Bearing(270.0), added.water)
        }

    @Test
    fun `the clipboard is read only when the rider asks to paste`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitLoaded()
                viewModel.onIntent(SpotMapIntent.ChooseSource(PlaceSource.COORDINATES))
                awaitState { it.panel is SpotMapPanel.PlaceByText }
                assertEquals(0, clipboard.reads)

                viewModel.onIntent(SpotMapIntent.PastePlace)
                awaitState { (it.panel as? SpotMapPanel.PlaceByText)?.problem == PlaceProblem.NOTHING_TO_PASTE }
                assertEquals(1, clipboard.reads)
                cancelAndIgnoreRemainingEvents()
            }
        }

    /** The first two steps: the pin on the beach and the water to the west of it. */
    private fun SpotMapViewModel.placeOnBeach() {
        onIntent(SpotMapIntent.PlaceHere(beach))
        onIntent(SpotMapIntent.TapWater(westOfBeach))
        onIntent(SpotMapIntent.Next)
    }

    /** The map with the rider's [count] spots, after the first refresh. */
    private suspend fun ReceiveTurbine<SpotMapState>.awaitLoaded(count: Int = 0): SpotMapState =
        awaitState { it.map?.markers?.size == count && it.inputs.refresh.finished && !it.inputs.refresh.refreshing }

    private suspend fun ReceiveTurbine<SpotMapState>.awaitState(predicate: (SpotMapState) -> Boolean): SpotMapState {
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
