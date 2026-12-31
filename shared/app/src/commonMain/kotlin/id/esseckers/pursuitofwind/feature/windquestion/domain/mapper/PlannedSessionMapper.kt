package id.esseckers.pursuitofwind.feature.windquestion.domain.mapper

import id.esseckers.pursuitofwind.core.domain.mapper.DayDecisionsMapper
import id.esseckers.pursuitofwind.core.domain.mapper.RidingWindMapper
import id.esseckers.pursuitofwind.data.model.PlannedSession
import id.esseckers.pursuitofwind.data.model.Profile
import id.esseckers.pursuitofwind.data.model.Spot
import id.esseckers.pursuitofwind.engine.model.DayDecision
import id.esseckers.pursuitofwind.engine.model.ForecastHour
import id.esseckers.pursuitofwind.engine.model.SpotForecast
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * The session a rider sets out for when they open the way to a spot or share it at [now]. The question about it is due when
 * its window is over, or [askAfter] from [now] in a build for testing.
 */
internal class PlannedSessionMapper(
    private val now: Instant,
    private val riderZone: TimeZone,
    private val askAfter: Duration?,
) {
    /**
     * The window the app recommends at [spot] on [date], or its next one without a date: the same times and wind as on the
     * rider's screen. Null when it recommends none.
     */
    fun map(
        profile: Profile,
        spot: Spot,
        hours: List<ForecastHour>,
        date: LocalDate?,
    ): PlannedSession? {
        val config = spot.toSpotConfig()
        val window =
            DayDecisionsMapper
                .decide(listOf(SpotForecast(config, hours)), profile.rider, now, riderZone)
                .filterIsInstance<DayDecision.Go>()
                .firstOrNull { date == null || it.date == date }
                ?.window
        val winds = window?.let { RidingWindMapper.meanWinds(it, config, hours, profile.rider) }
        // A window with no time left on the water has no hours to compare the wind of.
        return if (winds.isNullOrEmpty()) {
            null
        } else {
            PlannedSession(
                spotId = spot.id,
                start = window.usableStart,
                end = window.end,
                windLow = winds.min(),
                windHigh = winds.max(),
                askAt = askAfter?.let { now + it } ?: window.end,
            )
        }
    }
}
