package id.esseckers.pursuitofwind.feature.spots.presentation.mapper

import id.esseckers.pursuitofwind.core.map.MapWindUi
import id.esseckers.pursuitofwind.data.model.Cached
import id.esseckers.pursuitofwind.data.model.Profile
import id.esseckers.pursuitofwind.data.model.WindUnit
import id.esseckers.pursuitofwind.engine.model.Bearing
import id.esseckers.pursuitofwind.engine.model.ForecastHour
import id.esseckers.pursuitofwind.engine.model.SpotForecast
import id.esseckers.pursuitofwind.engine.model.WindSpeed
import id.esseckers.pursuitofwind.feature.spotdetail.NORDSTRAND
import id.esseckers.pursuitofwind.feature.spotdetail.SATURDAY
import id.esseckers.pursuitofwind.feature.spotdetail.alex
import id.esseckers.pursuitofwind.feature.spotdetail.at
import id.esseckers.pursuitofwind.feature.spotdetail.nordstrand
import id.esseckers.pursuitofwind.feature.spotdetail.saturdayOn
import id.esseckers.pursuitofwind.feature.spots.domain.entity.SpotForecastsEntity
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.nanoseconds
import kotlin.time.Instant

class WindNowMapperTest {
    private val hours = saturdayOn()

    private fun windAt(
        now: Instant,
        hours: List<ForecastHour> = this.hours,
        profile: Profile? = alex(),
        updatedAt: Instant? = now,
    ) = WindNowMapper.map(
        SpotForecastsEntity(profile, listOf(Cached(SpotForecast(nordstrand().toSpotConfig(), hours), updatedAt))),
        now,
    )[NORDSTRAND]

    private fun knots(
        value: Double,
        unit: WindUnit = WindUnit.KNOTS,
    ) = MapWindUi(from = Bearing(240.0), speed = WindSpeed.knots(value), unit = unit)

    @Test
    fun `the wind now is the one of the hour under way from its first moment to its last`() {
        assertEquals(knots(6.0), windAt(at(SATURDAY, 13) - 1.nanoseconds))
        assertEquals(knots(18.0), windAt(at(SATURDAY, 13)))
        assertEquals(knots(18.0), windAt(at(SATURDAY, 13, 59)))
        assertEquals(knots(20.0), windAt(at(SATURDAY, 14)))
    }

    @Test
    fun `the rider's unit goes with the wind`() {
        val unit = WindUnit.METERS_PER_SECOND

        assertEquals(knots(18.0, unit), windAt(at(SATURDAY, 13), profile = alex(unit)))
    }

    @Test
    fun `a forecast that does not reach this hour and a missing profile give no wind`() {
        assertEquals(null, windAt(at(SATURDAY, 13), hours = emptyList()))
        assertEquals(null, windAt(hours.first().start - 1.minutes))
        assertEquals(null, windAt(hours.last().start + 1.hours))
        assertEquals(null, windAt(at(SATURDAY, 13), profile = null))
    }

    @Test
    fun `a forecast fetched this morning still tells the wind now and yesterday's does not`() {
        val now = at(SATURDAY, 13)

        assertEquals(knots(18.0), windAt(now, updatedAt = now - 12.hours))
        assertEquals(null, windAt(now, updatedAt = now - 12.hours - 1.minutes))
        assertEquals(null, windAt(now, updatedAt = null))
    }
}
