package id.esseckers.pursuitofwind.feature.spotdetail.domain.mapper

import id.esseckers.pursuitofwind.engine.model.ForecastHour
import id.esseckers.pursuitofwind.feature.spotdetail.FRIDAY
import id.esseckers.pursuitofwind.feature.spotdetail.MONDAY
import id.esseckers.pursuitofwind.feature.spotdetail.SATURDAY
import id.esseckers.pursuitofwind.feature.spotdetail.SUNDAY
import id.esseckers.pursuitofwind.feature.spotdetail.alex
import id.esseckers.pursuitofwind.feature.spotdetail.at
import id.esseckers.pursuitofwind.feature.spotdetail.domain.entity.SpotEvaluationEntity
import id.esseckers.pursuitofwind.feature.spotdetail.forecast
import id.esseckers.pursuitofwind.feature.spotdetail.nordstrand
import id.esseckers.pursuitofwind.feature.spotdetail.saturdayOn
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toLocalDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class SpotEvaluationMapperTest {
    private fun evaluate(
        hours: List<ForecastHour> = saturdayOn(),
        now: Instant = at(SATURDAY, 8, 20),
        date: LocalDate? = null,
    ): SpotEvaluationEntity = SpotEvaluationMapper.evaluate(alex(), nordstrand(), hours, now, date)

    private fun SpotEvaluationEntity.dates() = hours.map { it.start.toLocalDateTime(zone).date }.distinct()

    @Test
    fun `without a date the day is today from the current hour on no past hours`() {
        val today = evaluate()

        assertEquals(at(SATURDAY, 8), today.hours.first().start)
        assertEquals(at(SATURDAY, 23), today.hours.last().start)
        assertEquals(listOf(SATURDAY), today.dates())
        assertEquals(SATURDAY, today.date)
        assertEquals(16, today.hours.size)
        assertEquals(at(SATURDAY, 20), evaluate(now = at(SATURDAY, 20, 59)).hours.first().start)
    }

    @Test
    fun `a given later day shows that whole day the one with the clock change 25 hours long`() {
        val sunday = evaluate(date = SUNDAY)

        assertEquals(listOf(SUNDAY), sunday.dates())
        assertEquals(SUNDAY, sunday.date)
        assertEquals(at(SUNDAY, 0), sunday.hours.first().start)
        assertEquals(25, sunday.hours.size)
        assertEquals(evaluate(date = MONDAY).hours.first().start, at(MONDAY, 0))
    }

    @Test
    fun `a day that is today in the past or not covered falls back to today`() {
        val today = evaluate().hours.map { it.start }

        assertEquals(today, evaluate(date = SATURDAY).hours.map { it.start })
        assertEquals(today, evaluate(date = FRIDAY).hours.map { it.start })
        // The cache ends on Monday at midnight.
        assertEquals(today, evaluate(date = LocalDate(2026, 10, 27)).hours.map { it.start })
        // Monday is only covered until its morning: not a whole day.
        assertEquals(today, evaluate(hours = forecast(count = 60) { 18.0 }, date = MONDAY).hours.map { it.start })
    }

    @Test
    fun `an old cache that no longer reaches today shows its first upcoming day`() {
        val old = evaluate(hours = forecast(count = 30) { 6.0 }, now = at(SUNDAY, 2), date = FRIDAY)

        assertEquals(listOf(SUNDAY), old.dates())
        assertTrue(evaluate(hours = emptyList()).hours.isEmpty())
    }

    @Test
    fun `windows are found in the hours of the day only`() {
        val windy =
            forecast { local -> if (local.hour in 13..16) 20.0 else 6.0 }

        val saturday = evaluate(hours = windy)
        val sunday = evaluate(hours = windy, date = SUNDAY)

        assertEquals(listOf(at(SATURDAY, 13)), saturday.windows.map { it.start })
        assertEquals(listOf(at(SUNDAY, 13)), sunday.windows.map { it.start })
        assertEquals(sunday.hours.size, sunday.verdicts.size)
    }

    @Test
    fun `a window cannot run past midnight where the day ends`() {
        val lateWind =
            forecast { local -> if (aroundMidnight(local)) 20.0 else 6.0 }

        val saturday = evaluate(hours = lateWind)

        assertTrue(saturday.windows.all { it.end <= at(SUNDAY, 0) })
    }

    @Test
    fun `every hour shown has its verdict`() {
        val evaluation = evaluate()

        assertEquals(evaluation.hours.size, evaluation.verdicts.size)
        assertEquals(evaluation.hours.map { it.start }, evaluation.verdicts.map { it.start })
    }

    @Test
    fun `the first window worth riding is the first one that qualifies`() {
        val evaluation = evaluate()

        assertEquals(at(SATURDAY, 13), SpotEvaluationMapper.firstWorthRiding(evaluation)?.start)
        assertNull(SpotEvaluationMapper.firstWorthRiding(evaluate(hours = forecast { 6.0 })))
    }

    @Test
    fun `a window that can no longer be reached is found but does not qualify`() {
        // Leaving at 15:00, the rider would arrive and be rigged at 17:30, after the window has ended.
        val evaluation = evaluate(now = at(SATURDAY, 15))

        assertEquals(1, evaluation.windows.size)
        assertFalse(evaluation.windows.single().qualifies)
        assertNull(SpotEvaluationMapper.firstWorthRiding(evaluation))
    }

    /** The four hours before and after the night between Saturday and Sunday. */
    private fun aroundMidnight(local: LocalDateTime): Boolean {
        val evening = local.date == SATURDAY && local.hour >= 20
        val night = local.date == SUNDAY && local.hour < 4
        return evening || night
    }
}
