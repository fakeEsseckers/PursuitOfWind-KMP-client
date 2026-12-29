package io.github.esseckers.pursuitofwind.data.repository

import io.github.esseckers.pursuitofwind.contract.GeoPointDto
import io.github.esseckers.pursuitofwind.contract.SpotUpdateDto
import io.github.esseckers.pursuitofwind.data.fake.FakeApiDriver
import io.github.esseckers.pursuitofwind.data.model.Cached
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.data.network.forwardingEngine
import io.ktor.http.HttpMethod
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** A refresh makes the cache the server's list, and never undoes a change that ran beside it. */
class SpotRefreshTest {
    @Test
    fun `a refresh drops a spot deleted elsewhere with its forecast`() =
        runTest {
            world {
                val alex = device()
                val added = alex.addSpot()
                alex.forecasts.refresh(added.id).value()
                alex.network.api.deleteSpot(added.id.value, FakeApiDriver.key(1))

                alex.spots.refresh().value()

                assertEquals(emptyList(), alex.cachedSpots())
                assertEquals(Cached(emptyList(), null), alex.forecasts.forecast(added.id).first())
            }
        }

    @Test
    fun `a refresh drops the forecast of a spot moved elsewhere`() =
        runTest {
            world {
                val alex = device()
                val spot = alex.addSpot()
                alex.forecasts.refresh(spot.id).value()
                val moved = SpotUpdateDto(spot.name, GeoPointDto(54.6, 8.35), spot.water.degrees, driveMinutes = 60)
                alex.network.api.updateSpot(spot.id.value, moved, FakeApiDriver.key(1))

                alex.spots.refresh().value()

                assertEquals(GeoPoint(54.6, 8.35), alex.cachedSpots().single().location)
                assertEquals(Cached(emptyList(), null), alex.forecasts.forecast(spot.id).first())
            }
        }

    @Test
    fun `a refresh answered before a spot was added does not take it away`() =
        runTest {
            val scope = this
            world {
                val held = HeldAnswers(HttpMethod.Get, path = "/v1/spots")
                val alex = device(scope.forwardingEngine({ server }, held.intercept))

                scope.duringRefresh(held, alex) { alex.addSpot() }

                assertEquals(listOf("Sandbank North"), alex.cachedSpots().map { it.name })
            }
        }

    @Test
    fun `a refresh answered before a change does not undo it`() =
        runTest {
            val scope = this
            world {
                val held = HeldAnswers(HttpMethod.Get, path = "/v1/spots")
                val alex = device(scope.forwardingEngine({ server }, held.intercept))
                val added = alex.addSpot()

                scope.duringRefresh(held, alex) {
                    alex.spots.change(added.id) { it.copy(name = "Sandbank South") }.value()
                }

                assertEquals(listOf("Sandbank South"), alex.cachedSpots().map { it.name })
            }
        }

    @Test
    fun `a refresh answered before a delete does not bring the spot back`() =
        runTest {
            val scope = this
            world {
                val held = HeldAnswers(HttpMethod.Get, path = "/v1/spots")
                val alex = device(scope.forwardingEngine({ server }, held.intercept))
                val added = alex.addSpot()

                scope.duringRefresh(held, alex) { alex.spots.remove(added.id).value() }

                assertEquals(emptyList(), alex.cachedSpots())
            }
        }

    /**
     * Starts a refresh of [device], lets the server answer it, and keeps the answer from the device while the rider makes
     * [change]; then lets it through and waits for both.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun TestScope.duringRefresh(
        held: HeldAnswers,
        device: DataHarness,
        change: suspend () -> Unit,
    ) {
        held.holding = true
        val refreshing = async { device.spots.refresh() }
        runCurrent()
        assertTrue(held.reached, "The refresh was not answered before the change")
        val changing = async { change() }
        runCurrent()
        held.release()
        refreshing.await().value()
        changing.await()
    }
}
