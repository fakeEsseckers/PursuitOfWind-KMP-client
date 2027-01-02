package id.esseckers.pursuitofwind.data.repository

import id.esseckers.pursuitofwind.data.fake.THURSDAY_MORNING
import id.esseckers.pursuitofwind.data.model.Cached
import id.esseckers.pursuitofwind.data.model.GeoPoint
import id.esseckers.pursuitofwind.data.network.forwardingEngine
import id.esseckers.pursuitofwind.engine.DecisionEngine
import id.esseckers.pursuitofwind.engine.model.ModelId
import id.esseckers.pursuitofwind.engine.model.SpotForecast
import id.esseckers.pursuitofwind.engine.model.SpotId
import io.ktor.http.HttpMethod
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

@OptIn(ExperimentalCoroutinesApi::class)
class ForecastRepositoryTest {
    @Test
    fun `a refresh caches 72 hours from the start of the current hour`() =
        runTest {
            world {
                val alex = device()
                val spot = alex.addSpot()
                clock.advanceBy(20.minutes)

                alex.forecasts.refresh(spot.id).value()
                val cached = alex.forecasts.forecast(spot.id).first()

                assertEquals(72, cached.value.size)
                assertEquals(THURSDAY_MORNING, cached.value.first().start)
                assertEquals(THURSDAY_MORNING + 71.hours, cached.value.last().start)
                assertEquals(
                    setOf(ModelId.ECMWF, ModelId.ICON, ModelId.GFS),
                    cached.value
                        .first()
                        .byModel.keys,
                )
                assertEquals(THURSDAY_MORNING + 20.minutes, cached.updatedAt)
            }
        }

    @Test
    fun `pulling to refresh again brings the next model run`() =
        runTest {
            world {
                val alex = device()
                val spot = alex.addSpot()

                alex.forecasts.refresh(spot.id).value()
                val first = alex.forecasts.forecast(spot.id).first()
                clock.advanceBy(1.minutes)
                alex.forecasts.refresh(spot.id).value()
                val second = alex.forecasts.forecast(spot.id).first()

                assertEquals(first.value.map { it.start }, second.value.map { it.start })
                assertNotEquals(first.value, second.value)
                assertEquals(THURSDAY_MORNING + 1.minutes, second.updatedAt)
            }
        }

    @Test
    fun `the forecasts of several spots come together and a spot without one has no hours`() =
        runTest {
            world {
                val alex = device()
                val (bay, lagoon) = listOf("Nordstrand Bay", "Salt Lagoon").map { alex.addSpot(it).id }
                alex.forecasts.refresh(bay).value()

                val together = alex.forecasts.forecastsOf(listOf(bay, lagoon)).first()

                assertEquals(setOf(bay, lagoon), together.keys)
                assertEquals(alex.forecasts.forecast(bay).first(), together[bay])
                assertEquals(Cached(emptyList(), updatedAt = null), together[lagoon])
                assertEquals(emptyMap(), alex.forecasts.forecastsOf(emptyList()).first())
            }
        }

    @Test
    fun `cached profile spots and forecasts go into the decision engine unchanged`() =
        runTest {
            world {
                val alex = device()
                alex.profiles.save(ALEX).value()
                listOf("Nordstrand Bay", "Salt Lagoon").forEach { alex.forecasts.refresh(alex.addSpot(it).id).value() }

                val rider =
                    requireNotNull(
                        alex.profiles.profile
                            .first()
                            .value,
                    ).rider
                val forecasts =
                    alex.cachedSpots().map { spot ->
                        SpotForecast(
                            spot.toSpotConfig(),
                            alex.forecasts
                                .forecast(spot.id)
                                .first()
                                .value,
                        )
                    }
                val days = DecisionEngine.decideDays(forecasts, rider, clock.now())

                assertTrue(days.size in 3..4, "one decision per local day of the forecast, was ${days.size}")
                assertEquals(days.map { it.date }.sorted(), days.map { it.date })
            }
        }

    @Test
    fun `a forecast answered after its spot moved is dropped and the new place's is fetched`() =
        runTest {
            val scope = this
            world {
                val held = HeldAnswers(HttpMethod.Get, path = "/v1/spots/spt_0001/forecast")
                val alex = device(scope.forwardingEngine({ server }, held.intercept))
                val spot = alex.addSpot()

                scope.duringForecast(held, alex, spot.id) {
                    alex.spots.change(spot.id) { it.copy(location = GeoPoint(54.6, 8.35)) }.value()
                }

                assertEquals(2, held.sent)
                val cached = alex.forecasts.forecast(spot.id).first()
                assertEquals(72, cached.value.size)
                assertEquals(THURSDAY_MORNING, cached.updatedAt)
            }
        }

    @Test
    fun `a forecast answered after its spot was only renamed is kept`() =
        runTest {
            val scope = this
            world {
                val held = HeldAnswers(HttpMethod.Get, path = "/v1/spots/spt_0001/forecast")
                val alex = device(scope.forwardingEngine({ server }, held.intercept))
                val spot = alex.addSpot()

                scope.duringForecast(held, alex, spot.id) { alex.spots.change(spot.id) { it.copy(name = "Sandbank South") }.value() }

                assertEquals(1, held.sent)
                assertEquals(
                    72,
                    alex.forecasts
                        .forecast(spot.id)
                        .first()
                        .value.size,
                )
            }
        }

    @Test
    fun `a spot deleted while its forecast is fetched leaves nothing behind and is no failure`() =
        runTest {
            val scope = this
            for (beforeServer in listOf(false, true)) {
                world {
                    val held = HeldAnswers(HttpMethod.Get, path = "/v1/spots/spt_0001/forecast", beforeServer = beforeServer)
                    val alex = device(scope.forwardingEngine({ server }, held.intercept))
                    val spot = alex.addSpot()

                    scope.duringForecast(held, alex, spot.id) { alex.spots.remove(spot.id).value() }

                    assertEquals(Cached(emptyList(), null), alex.forecasts.forecast(spot.id).first(), "beforeServer = $beforeServer")
                }
            }
        }

    /** Starts fetching the forecast of [spotId], makes [change] while the request is held, and waits for the fetch to work. */
    private suspend fun TestScope.duringForecast(
        held: HeldAnswers,
        device: DataHarness,
        spotId: SpotId,
        change: suspend () -> Unit,
    ) {
        held.holding = true
        val fetching = async { device.forecasts.refresh(spotId) }
        runCurrent()
        assertTrue(held.reached, "The forecast was not asked for before the change")
        change()
        held.release()
        fetching.await().value()
    }
}
