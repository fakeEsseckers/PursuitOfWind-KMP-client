package io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.mapper

import io.github.esseckers.pursuitofwind.core.ui.Compass
import io.github.esseckers.pursuitofwind.core.ui.DayLabel
import io.github.esseckers.pursuitofwind.data.model.WindUnit
import io.github.esseckers.pursuitofwind.engine.model.ForecastHour
import io.github.esseckers.pursuitofwind.engine.model.Reason
import io.github.esseckers.pursuitofwind.engine.model.Verdict
import io.github.esseckers.pursuitofwind.engine.model.WindSpeed
import io.github.esseckers.pursuitofwind.feature.spotdetail.BERLIN
import io.github.esseckers.pursuitofwind.feature.spotdetail.MONDAY
import io.github.esseckers.pursuitofwind.feature.spotdetail.SATURDAY
import io.github.esseckers.pursuitofwind.feature.spotdetail.SUNDAY
import io.github.esseckers.pursuitofwind.feature.spotdetail.alex
import io.github.esseckers.pursuitofwind.feature.spotdetail.at
import io.github.esseckers.pursuitofwind.feature.spotdetail.domain.mapper.SpotEvaluationMapper
import io.github.esseckers.pursuitofwind.feature.spotdetail.forecast
import io.github.esseckers.pursuitofwind.feature.spotdetail.nordstrand
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.ChartWindowUi
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.HourWindow
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.Selection
import io.github.esseckers.pursuitofwind.feature.spotdetail.saturdayOn
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class SpotForecastMapperTest {
    private val saturday820 = at(SATURDAY, 8, 20)

    private fun mapper(
        hours: List<ForecastHour> = saturdayOn(),
        now: Instant = saturday820,
        unit: WindUnit = WindUnit.KNOTS,
        date: LocalDate? = null,
    ) = SpotForecastMapper(alex(unit), SpotEvaluationMapper.evaluate(alex(unit), nordstrand(), hours, now, date), now)

    private fun SpotForecastMapper.indexAt(start: Instant): Int = chart().hours.indexOfFirst { it.start == start }

    @Test
    fun `today's chart starts at the current hour and ends at midnight`() {
        val today = mapper()

        assertEquals(DayLabel.Today, today.day)
        assertEquals(16, today.chart().hours.size)
        assertEquals(
            at(SATURDAY, 8),
            today
                .chart()
                .hours
                .first()
                .start,
        )
        assertTrue(today.chart().startsNow)
        assertEquals(1f / 3, today.nowOffset!!, 0.001f)
    }

    @Test
    fun `another day has its whole day its own name and no current time`() {
        val sunday = mapper(date = SUNDAY)
        val monday = mapper(date = MONDAY)

        assertEquals(DayLabel.Tomorrow, sunday.day)
        assertEquals(DayLabel.Weekday(DayOfWeek.MONDAY), monday.day)
        assertEquals(25, sunday.chart().hours.size)
        assertFalse(sunday.chart().startsNow)
        assertNull(sunday.nowOffset)
    }

    @Test
    fun `bars carry the verdict of their hour and the window worth riding is marked`() {
        val forecast = mapper()
        val chart = forecast.chart()

        assertEquals(
            listOf("13:00", "14:00", "15:00", "16:00"),
            chart.hours.filter { it.verdict == Verdict.GO }.map { it.label },
        )
        assertEquals(listOf(ChartWindowUi(forecast.indexAt(at(SATURDAY, 13)), forecast.indexAt(at(SATURDAY, 16)), true)), chart.windows)
        assertEquals(20, chart.hours[forecast.indexAt(at(SATURDAY, 14))].mean)
        assertEquals(24, chart.hours[forecast.indexAt(at(SATURDAY, 14))].gust)
    }

    @Test
    fun `every hour knows whether it is in a session window`() {
        val hours = mapper().chart().hours
        val tooLate = mapper(now = at(SATURDAY, 13)).chart().hours

        assertEquals(
            listOf("13:00", "14:00", "15:00", "16:00"),
            hours.filter { it.window == HourWindow.SESSION }.map { it.label },
        )
        assertEquals(setOf(HourWindow.NONE, HourWindow.SESSION), hours.map { it.window }.toSet())
        // The same wind, but too late to be worth the drive: the window is there, muted.
        assertTrue(HourWindow.TOO_SHORT in tooLate.map { it.window })
        assertFalse(HourWindow.SESSION in tooLate.map { it.window })
    }

    @Test
    fun `the band spans the lowest and the highest model and needs two models`() {
        val one = mapper(hours = saturdayOn(withGfs = true)).chart().hours.first()
        val agreeing = mapper().chart().hours.first()

        assertEquals(WindSpeed.knots(6.0).metersPerSecond, one.spreadLowMs!!, 1e-9)
        assertEquals(WindSpeed.knots(10.0).metersPerSecond, one.spreadHighMs!!, 1e-9)
        // ECMWF and ICON alone agree exactly: a band of zero height, but still two models.
        assertEquals(agreeing.spreadLowMs, agreeing.spreadHighMs)
        val single = forecast { 6.0 }.map { it.copy(byModel = it.byModel.filterKeys { model -> model.value == "ecmwf" }) }
        assertNull(
            mapper(hours = single)
                .chart()
                .hours
                .first()
                .spreadLowMs,
        )
    }

    @Test
    fun `the day of the clock change keeps both labels of the repeated hour apart`() {
        val hours = mapper(date = SUNDAY).chart().hours

        assertTrue("02:00 UTC+2" in hours.map { it.label } && "02:00 UTC+1" in hours.map { it.label }, hours.map { it.label }.toString())
        assertEquals(hours.size, hours.map { it.label }.toSet().size)
        assertEquals(DayLabel.Tomorrow, hours.first().day)
    }

    @Test
    fun `the time axis has a label every third hour`() {
        val labeled =
            mapper(date = SUNDAY)
                .chart()
                .hours
                .filter { it.showLabel }
                .map { it.label }

        assertEquals(listOf("00:00", "03:00", "06:00", "09:00"), labeled.take(4))
    }

    @Test
    fun `the first window worth riding is chosen first else the first hour`() {
        val forecast = mapper()
        val windowStart = forecast.indexAt(at(SATURDAY, 13))

        assertEquals(windowStart, forecast.indexOf(Selection.First))
        assertEquals(forecast.indexAt(at(SATURDAY, 15)), forecast.indexOf(Selection.Hour(at(SATURDAY, 15))))
        // An hour that is not on the chart: the default hour.
        assertEquals(windowStart, forecast.indexOf(Selection.Hour(at(SATURDAY, 7))))
        assertEquals(windowStart, forecast.indexOf(Selection.Hour(at(SUNDAY, 15))))
        assertEquals(0, mapper(hours = forecast { 6.0 }).indexOf(Selection.First))
        // Today without a window: the first hour shown, whatever the time.
        assertEquals(0, mapper(hours = forecast { 6.0 }, now = at(SATURDAY, 22)).indexOf(Selection.First))
    }

    @Test
    fun `another day without a window opens inside the riding hours and not at midnight`() {
        val sunday = mapper(hours = forecast { 6.0 }, date = SUNDAY)
        val chosen = sunday.indexOf(Selection.First)
        val darkReasons = setOf(Reason.DARK, Reason.OUTSIDE_RIDING_HOURS)

        assertTrue(chosen > 0)
        assertTrue((0 until chosen).all { sunday.details(it).reason in darkReasons })
        assertFalse(sunday.details(chosen).reason in darkReasons)
        assertTrue(sunday.chart().hours[chosen].daylight)
    }

    @Test
    fun `the day is named against the spots own today which can be a day ahead of the riders`() {
        val auckland = TimeZone.of("Pacific/Auckland")
        val spot = nordstrand().let { it.copy(spot = it.spot.copy(timeZone = auckland)) }
        // 14:00 in Berlin on Saturday is already 01:00 on Sunday in Auckland.
        val now = at(SATURDAY, 14)
        val forecast = SpotForecastMapper(alex(), SpotEvaluationMapper.evaluate(alex(), spot, saturdayOn(), now), now)

        assertEquals(DayLabel.Today, forecast.day)
        assertEquals(
            DayLabel.Today,
            forecast
                .chart()
                .hours
                .first()
                .day,
        )
    }

    @Test
    fun `a window too short for the drive is not the chosen hour`() {
        assertEquals(0, mapper(now = at(SATURDAY, 13)).indexOf(Selection.First))
    }

    @Test
    fun `the details of an hour name its most severe reason only`() {
        val forecast = mapper(hours = saturdayOn(withGfs = true))
        val light = forecast.details(0)
        val good = forecast.details(forecast.indexAt(at(SATURDAY, 14)))

        assertEquals(Verdict.NO_GO, light.verdict)
        // Before the riding hours, and too light: the more severe of the two.
        assertEquals(Reason.OUTSIDE_RIDING_HOURS, light.reason)
        assertEquals("08:00", light.time)
        assertEquals(Compass.SW, light.compass)
        assertEquals(14, light.tempC)
        assertEquals(Verdict.GO, good.verdict)
        assertNull(good.reason)
        assertNotNull(good.kiteM2)
    }

    @Test
    fun `the details of an hour say whether the rider rents kites so that a reason about kites is worded for it`() {
        val renter = alex().copy(rentalKites = true)
        val rented = SpotForecastMapper(renter, SpotEvaluationMapper.evaluate(renter, nordstrand(), saturdayOn(), saturday820), saturday820)

        assertEquals(false, mapper().details(0).rentalKites)
        assertEquals(true, rented.details(0).rentalKites)
    }

    @Test
    fun `wind is rounded in the unit of the rider`() {
        val forecast = mapper(unit = WindUnit.METERS_PER_SECOND)
        val details = forecast.details(forecast.indexAt(at(SATURDAY, 14)))

        assertEquals(10, details.mean)
        assertEquals(WindUnit.METERS_PER_SECOND, details.unit)
        assertEquals(listOf(5, 10, 15), forecast.chart().grid.map { it.value })
    }
}
