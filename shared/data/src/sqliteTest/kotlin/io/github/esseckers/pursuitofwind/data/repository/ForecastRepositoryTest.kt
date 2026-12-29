package io.github.esseckers.pursuitofwind.data.repository

import io.github.esseckers.pursuitofwind.data.fake.THURSDAY_MORNING
import io.github.esseckers.pursuitofwind.engine.DecisionEngine
import io.github.esseckers.pursuitofwind.engine.model.ModelId
import io.github.esseckers.pursuitofwind.engine.model.SpotForecast
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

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
}
