package io.github.esseckers.pursuitofwind.feature.spotdetail.domain.mapper

import io.github.esseckers.pursuitofwind.data.model.MySpot
import io.github.esseckers.pursuitofwind.data.model.Profile
import io.github.esseckers.pursuitofwind.engine.DecisionEngine
import io.github.esseckers.pursuitofwind.engine.model.ForecastHour
import io.github.esseckers.pursuitofwind.engine.model.SessionWindow
import io.github.esseckers.pursuitofwind.feature.spotdetail.domain.entity.SpotEvaluationEntity
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** The engine's answer for one day at one spot, and the rule for which of its windows the rider is shown first. */
internal object SpotEvaluationMapper {
    /**
     * The hours of one day at the spot, judged for the rider: the day of [date] (local to the spot) when it is a later
     * day the cache covers until midnight, otherwise today, from the hour that has not ended by [now]. A day that is
     * today, in the past, or not covered falls back to today, so the screen always has a day to show. The windows are
     * found in that day's hours only, so none reaches past midnight.
     */
    fun evaluate(
        profile: Profile,
        spot: MySpot,
        hours: List<ForecastHour>,
        now: Instant,
        date: LocalDate? = null,
    ): SpotEvaluationEntity {
        val config = spot.toSpotConfig()
        val shown = dayHours(hours, now, config.timeZone, date)
        val verdicts = shown.map { DecisionEngine.evaluateHour(it, profile.rider, config) }
        return SpotEvaluationEntity(shown, verdicts, DecisionEngine.findWindows(verdicts, config, profile.rider, now), config.timeZone)
    }

    /** The first window worth riding, if any. */
    fun firstWorthRiding(evaluation: SpotEvaluationEntity): SessionWindow? = evaluation.windows.firstOrNull { it.qualifies }

    private fun dayHours(
        hours: List<ForecastHour>,
        now: Instant,
        zone: TimeZone,
        date: LocalDate?,
    ): List<ForecastHour> {
        val byDate = hours.sortedBy { it.start }.filter { it.start + 1.hours > now }.groupBy { it.start.toLocalDateTime(zone).date }
        val today = byDate.keys.firstOrNull() ?: return emptyList()
        val day = date?.takeIf { it > today && coversUntilMidnight(byDate, it, zone) } ?: today
        return byDate.getValue(day)
    }

    /** True when the cache has [date]'s hours up to midnight: more days follow, or its last hour ends on the next date. */
    private fun coversUntilMidnight(
        byDate: Map<LocalDate, List<ForecastHour>>,
        date: LocalDate,
        zone: TimeZone,
    ): Boolean {
        val last = byDate[date]?.last() ?: return false
        return byDate.keys.any { it > date } || (last.start + 1.hours).toLocalDateTime(zone).date > date
    }
}
