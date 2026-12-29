package io.github.esseckers.pursuitofwind.data.repository

import io.github.esseckers.pursuitofwind.data.fake.NetworkMode
import io.github.esseckers.pursuitofwind.data.model.Spot
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** Which spots are in the daily forecast: the phone's own choice, kept beside the cache. */
class ForecastChoiceTest {
    @Test
    fun `a new spot is in the forecast and the choice to leave it out survives a refresh and an offline phone`() =
        runTest {
            world {
                val alex = device()
                val kept = alex.addSpot("Dune Point")
                val left = alex.addSpot("Salt Lagoon")
                assertEquals(listOf(kept, left), alex.inForecast())

                server.networkMode = NetworkMode.OFFLINE
                alex.spots.setInForecast(left.id, inForecast = false).value()
                assertEquals(listOf(kept), alex.inForecast())
                server.networkMode = NetworkMode.NORMAL
                alex.spots.refresh().value()

                assertEquals(listOf(kept), alex.inForecast())
                assertEquals(listOf(kept, left), alex.cachedSpots())
                alex.spots.setInForecast(left.id, inForecast = true).value()
                assertEquals(listOf(kept, left), alex.inForecast())
            }
        }

    @Test
    fun `a deleted spot that was left out comes back left out`() =
        runTest {
            world {
                val alex = device()
                val left = alex.addSpot("Salt Lagoon")
                val kept = alex.addSpot("Dune Point")
                for (spot in listOf(left, kept)) alex.spots.remove(spot.id).value()

                val leftAgain = alex.spots.addAgain(left, inForecast = false).value()
                val keptAgain = alex.spots.addAgain(kept, inForecast = true).value()

                assertEquals(left.copy(id = leftAgain.id), leftAgain)
                assertEquals(listOf(keptAgain), alex.inForecast())
                assertEquals(setOf(leftAgain.id), alex.settings.spotsLeftOut.first())
            }
        }

    @Test
    fun `the choice about a spot goes with the spot`() =
        runTest {
            world {
                val alex = device()
                val spot = alex.addSpot()
                alex.spots.setInForecast(spot.id, inForecast = false).value()

                alex.spots.remove(spot.id).value()

                assertEquals(emptySet(), alex.settings.spotsLeftOut.first())
            }
        }

    private suspend fun DataHarness.inForecast(): List<Spot> =
        spots.forecastChoice
            .first()
            .inForecast.value
}
