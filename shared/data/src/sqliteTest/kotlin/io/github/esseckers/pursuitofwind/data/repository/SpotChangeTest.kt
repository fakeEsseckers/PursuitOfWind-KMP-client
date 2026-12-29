package io.github.esseckers.pursuitofwind.data.repository

import io.github.esseckers.pursuitofwind.contract.ProblemCode
import io.github.esseckers.pursuitofwind.data.fake.FakeApiDriver
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.Cached
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.data.model.Outcome
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.data.model.errorOrNull
import io.github.esseckers.pursuitofwind.data.network.forwardingEngine
import io.github.esseckers.pursuitofwind.engine.DecisionEngine
import io.github.esseckers.pursuitofwind.engine.model.Bearing
import io.ktor.http.HttpMethod
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

/** Changing a spot: what is sent, what stays, and changes that meet. */
@OptIn(ExperimentalCoroutinesApi::class)
class SpotChangeTest {
    @Test
    fun `a changed spot has its new name place water and drive`() =
        runTest {
            world {
                val alex = device()
                val added = alex.addSpot()
                val there = GeoPoint(54.6, 8.35)

                val moved =
                    alex.spots
                        .change(added.id) {
                            it.copy(name = "Sandbank South", location = there, water = Bearing(SOUTH_WEST), drive = 90.minutes)
                        }.changed()

                assertEquals(added.id, moved.id)
                assertEquals("Sandbank South", moved.name)
                assertEquals(there, moved.location)
                assertEquals(90.minutes, moved.drive)
                assertEquals(DecisionEngine.sectorsFacing(Bearing(SOUTH_WEST)).rideable, moved.rideableSectors.single())
                assertEquals(listOf(moved), alex.cachedSpots())
            }
        }

    @Test
    fun `a spot that moved loses the forecast of its old place and one only renamed keeps it`() =
        runTest {
            world {
                val alex = device()
                val spot = alex.addSpot()
                val there = GeoPoint(54.6, 8.35)
                alex.forecasts.refresh(spot.id).value()
                val fetched = alex.forecasts.forecast(spot.id).first()

                alex.spots.change(spot.id) { it.copy(name = "Sandbank South", water = Bearing(SOUTH_WEST)) }.changed()
                assertEquals(fetched, alex.forecasts.forecast(spot.id).first())

                alex.spots.change(spot.id) { it.copy(location = there) }.changed()
                assertEquals(Cached(emptyList(), null), alex.forecasts.forecast(spot.id).first())
            }
        }

    @Test
    fun `changes of one spot made while another is on its way keep each other's fields`() =
        runTest {
            val scope = this
            world {
                val held = HeldAnswers(HttpMethod.Put, path = "/v1/spots/spt_0001")
                val alex = device(scope.forwardingEngine({ server }, held.intercept))
                val spot = alex.addSpot()
                held.holding = true

                val renaming = scope.async { alex.spots.change(spot.id) { it.copy(name = "Sandbank South") } }
                scope.runCurrent()
                val driving = scope.async { alex.spots.change(spot.id) { it.copy(drive = 90.minutes) } }
                scope.runCurrent()
                assertTrue(held.reached)
                held.release()
                renaming.await().changed()
                driving.await().changed()

                alex.spots.refresh().value()
                assertEquals(listOf("Sandbank South" to 90.minutes), alex.cachedSpots().map { it.name to it.drive })
            }
        }

    @Test
    fun `a spot deleted on another device cannot be changed`() =
        runTest {
            world {
                val alex = device()
                val spot = alex.addSpot()
                alex.network.api.deleteSpot(spot.id.value, FakeApiDriver.key(1))

                assertEquals(
                    AppError.Rejected(404, ProblemCode.NOT_FOUND),
                    alex.spots.change(spot.id) { it.copy(drive = 90.minutes) }.errorOrNull(),
                )

                alex.spots.refresh().value()
                assertNull(alex.spots.change(spot.id) { it.copy(drive = 90.minutes) }.value())
            }
        }

    /** The spot as the server has it after a change that went through. */
    private fun Outcome<Spot?>.changed(): Spot = assertNotNull(value())

    private companion object {
        const val SOUTH_WEST = 225.0
    }
}
