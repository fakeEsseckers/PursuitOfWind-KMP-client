package id.esseckers.pursuitofwind.feature.windquestion.domain.mapper

import id.esseckers.pursuitofwind.data.model.PlannedSession
import id.esseckers.pursuitofwind.engine.model.ForecastHour
import id.esseckers.pursuitofwind.engine.model.WindSpeed
import id.esseckers.pursuitofwind.feature.today.BERLIN
import id.esseckers.pursuitofwind.feature.today.FRIDAY
import id.esseckers.pursuitofwind.feature.today.SATURDAY
import id.esseckers.pursuitofwind.feature.today.SUNDAY
import id.esseckers.pursuitofwind.feature.today.THURSDAY
import id.esseckers.pursuitofwind.feature.today.THURSDAY_8AM
import id.esseckers.pursuitofwind.feature.today.alex
import id.esseckers.pursuitofwind.feature.today.at
import id.esseckers.pursuitofwind.feature.today.day
import id.esseckers.pursuitofwind.feature.today.domain.entity.SpotForecastEntity
import id.esseckers.pursuitofwind.feature.today.domain.mapper.TodayEvaluationMapper
import id.esseckers.pursuitofwind.feature.today.saturdayOn
import id.esseckers.pursuitofwind.feature.today.spot
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class PlannedSessionMapperTest {
    private val nordstrand = spot("nordstrand-bay")

    private fun planned(
        hours: List<ForecastHour> = saturdayOn(),
        date: LocalDate? = null,
        now: Instant = THURSDAY_8AM,
        askAfter: Duration? = null,
    ): PlannedSession? = PlannedSessionMapper(now, BERLIN, askAfter).map(alex(), nordstrand, hours, date)

    @Test
    fun `the recommended window is kept with its wind and asked about once it is over`() {
        assertEquals(
            PlannedSession(
                spotId = nordstrand.id,
                start = at(SATURDAY, 13),
                end = at(SATURDAY, 17),
                windLow = WindSpeed.knots(18.0),
                windHigh = WindSpeed.knots(22.0),
                askAt = at(SATURDAY, 17),
            ),
            planned(),
        )
    }

    @Test
    fun `a build for testing asks soon after the rider sets out`() {
        assertEquals(THURSDAY_8AM + 30.seconds, planned(askAfter = 30.seconds)?.askAt)
        assertEquals(at(SATURDAY, 17), planned(askAfter = 30.seconds)?.end)
    }

    @Test
    fun `the day the rider set out from counts and without one the next recommended day does`() {
        val twoDays = day(THURSDAY) { 6.0 } + day(FRIDAY) { 18.0 } + day(SATURDAY) { 20.0 }

        assertEquals(WindSpeed.knots(20.0), planned(twoDays, date = SATURDAY)?.windLow)
        assertEquals(WindSpeed.knots(18.0), planned(twoDays, date = null)?.windLow)
    }

    @Test
    fun `there is nothing to ask about where the app recommends no window`() {
        assertNull(planned(date = THURSDAY), "a NO-GO day")
        assertNull(planned(date = SUNDAY), "a day the forecast does not cover")
        assertNull(planned(hours = emptyList()), "no forecast yet")
        assertNull(planned(hours = day(THURSDAY) { 6.0 }), "no wind at all")
    }

    @Test
    fun `the hours and the wind are those of the day's card once the time to leave has passed`() {
        // 2 h drive and 30 min to rig: leaving at 08:00 means riding from 10:30. The morning is lighter.
        val windyToday = day(THURSDAY) { hour -> if (hour < 10) 14.0 else 18.0 }
        val card = TodayEvaluationMapper.evaluate(alex(), listOf(SpotForecastEntity(nordstrand, windyToday)), THURSDAY_8AM, BERLIN).single()

        val session = assertNotNull(planned(windyToday, date = THURSDAY))

        assertEquals(at(THURSDAY, 10, 30), session.start)
        assertEquals(card.windLow to card.windHigh, session.windLow to session.windHigh)
    }
}
