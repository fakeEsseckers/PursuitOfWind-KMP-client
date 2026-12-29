package io.github.esseckers.pursuitofwind.data.repository

import io.github.esseckers.pursuitofwind.contract.ProblemCode
import io.github.esseckers.pursuitofwind.data.fake.FakeApiDriver
import io.github.esseckers.pursuitofwind.data.fake.NetworkMode
import io.github.esseckers.pursuitofwind.data.fake.THURSDAY_MORNING
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.Cached
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.data.model.errorOrNull
import io.github.esseckers.pursuitofwind.data.network.fakeServer
import io.github.esseckers.pursuitofwind.data.network.forwardingEngine
import io.github.esseckers.pursuitofwind.engine.DecisionEngine
import io.github.esseckers.pursuitofwind.engine.model.Bearing
import io.github.esseckers.pursuitofwind.engine.model.ShoreSectors
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.time.Duration.Companion.minutes

/** The rider's own spots: what adding, changing and deleting them does on the server and in the cache. */
class SpotRepositoryTest {
    @Test
    fun `an added spot is cached with the sectors of its water and comes back from the server`() =
        runTest {
            world {
                val alex = device()

                val added = alex.addSpot(drive = 75.minutes)

                assertEquals(listOf(added), alex.cachedSpots())
                assertEquals(75.minutes, added.toSpotConfig().drive)
                assertEquals(
                    DecisionEngine.sectorsFacing(added.water),
                    ShoreSectors(added.rideableSectors.single(), added.dangerSectors.single()),
                )
                alex.spots.refresh().value()
                assertEquals(Cached(listOf(added), THURSDAY_MORNING), alex.spots.spots.first())
            }
        }

    @Test
    fun `spots come by name`() =
        runTest {
            world {
                val alex = device()

                listOf("Salt Lagoon", "Dune Point", "Lake Weiss").forEach { alex.addSpot(it) }

                assertEquals(listOf("Dune Point", "Lake Weiss", "Salt Lagoon"), alex.cachedSpots().map { it.name })
            }
        }

    @Test
    fun `a changed spot has its new name place water and drive`() =
        runTest {
            world {
                val alex = device()
                val added = alex.addSpot()

                val moved = alex.spots.change(added.id, "Sandbank South", GeoPoint(54.6, 8.35), Bearing(SOUTH_WEST), 90.minutes).value()

                assertEquals(added.id, moved.id)
                assertEquals("Sandbank South", moved.name)
                assertEquals(GeoPoint(54.6, 8.35), moved.location)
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

                alex.spots.change(spot.id, "Sandbank South", spot.location, Bearing(SOUTH_WEST), 90.minutes).value()
                assertEquals(fetched, alex.forecasts.forecast(spot.id).first())

                alex.spots.change(spot.id, "Sandbank South", there, Bearing(SOUTH_WEST), 90.minutes).value()
                assertEquals(Cached(emptyList(), null), alex.forecasts.forecast(spot.id).first())
            }
        }

    @Test
    fun `another rider neither gets a spot nor can change it nor its forecast`() =
        runTest {
            world {
                val alex = device()
                val jonas = device()
                val added = alex.addSpot()

                jonas.spots.refresh().value()

                val notThere = AppError.Rejected(404, ProblemCode.NOT_FOUND)
                assertEquals(emptyList(), jonas.cachedSpots())
                assertEquals(notThere, jonas.spots.change(added.id, "Mine now", added.location, added.water, added.drive).errorOrNull())
                assertEquals(notThere, jonas.forecasts.refresh(added.id).errorOrNull())
                // "Deleted already", as far as Jonas can tell, and Alex still has it.
                jonas.spots.remove(added.id).value()
                alex.spots.refresh().value()
                assertEquals(listOf(added), alex.cachedSpots())
            }
        }

    @Test
    fun `a deleted spot goes with its forecast and a refresh does not bring it back`() =
        runTest {
            world {
                val alex = device()
                val kept = alex.addSpot("Dune Point")
                val deleted = alex.addSpot("Salt Lagoon")
                listOf(kept, deleted).forEach { alex.forecasts.refresh(it.id).value() }

                alex.spots.remove(deleted.id).value()

                assertEquals(listOf(kept), alex.cachedSpots())
                assertEquals(Cached(emptyList(), null), alex.forecasts.forecast(deleted.id).first())
                assertEquals(
                    THURSDAY_MORNING,
                    alex.forecasts
                        .forecast(kept.id)
                        .first()
                        .updatedAt,
                )
                alex.spots.refresh().value()
                assertEquals(listOf(kept), alex.cachedSpots())
            }
        }

    @Test
    fun `deleting a spot the server no longer has succeeds and an offline delete changes nothing`() =
        runTest {
            world {
                val alex = device()
                val added = alex.addSpot()

                server.networkMode = NetworkMode.OFFLINE
                assertEquals(AppError.Network, alex.spots.remove(added.id).errorOrNull())
                assertEquals(listOf(added), alex.cachedSpots())

                server.networkMode = NetworkMode.NORMAL
                alex.network.api.deleteSpot(added.id.value, FakeApiDriver.key(1))
                alex.spots.remove(added.id).value()
                assertEquals(emptyList(), alex.cachedSpots())
            }
        }

    @Test
    fun `another user signing in drops the spots and the profile of the previous one`() =
        runTest {
            world {
                val alex = device()
                alex.profiles.save(ALEX).value()
                alex.addSpot()
                // A new installation: the server creates a new user on the next call.
                alex.network.tokens.delete("installation_id")
                alex.network.tokens.delete("session")
                alex.network.clients.forgetTokens()

                alex.spots.refresh().value()

                assertNotEquals("usr_0001", alex.account.userId.value)
                assertEquals(emptyList(), alex.cachedSpots())
                assertEquals(Cached(null, null), alex.profiles.profile.first())
            }
        }

    @Test
    fun `a server that forgot its users empties the cache even when it hands out the same id`() =
        runTest {
            val scope = this
            world {
                var current = server
                val alex = device(scope.forwardingEngine({ current }))
                alex.addSpot()
                val before = alex.account.userId.value
                // The fake backend restarted: it knows no tokens and hands out the same ids again.
                current = scope.fakeServer(clock)

                alex.spots.refresh().value()

                assertEquals(before, alex.account.userId.value)
                assertEquals(emptyList(), alex.cachedSpots())
            }
        }

    private companion object {
        const val SOUTH_WEST = 225.0
    }
}
