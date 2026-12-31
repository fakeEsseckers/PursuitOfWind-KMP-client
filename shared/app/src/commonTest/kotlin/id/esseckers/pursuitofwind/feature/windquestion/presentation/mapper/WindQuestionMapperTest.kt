package id.esseckers.pursuitofwind.feature.windquestion.presentation.mapper

import id.esseckers.pursuitofwind.core.ui.DayLabel
import id.esseckers.pursuitofwind.core.ui.TimeRange
import id.esseckers.pursuitofwind.data.model.PlannedSession
import id.esseckers.pursuitofwind.data.model.WindUnit
import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.engine.model.WindSpeed
import id.esseckers.pursuitofwind.feature.today.BERLIN
import id.esseckers.pursuitofwind.feature.today.SATURDAY
import id.esseckers.pursuitofwind.feature.today.SUNDAY
import id.esseckers.pursuitofwind.feature.today.at
import id.esseckers.pursuitofwind.feature.windquestion.domain.entity.WindQuestionEntity
import id.esseckers.pursuitofwind.feature.windquestion.presentation.model.WindQuestionUi
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals

class WindQuestionMapperTest {
    private val session =
        PlannedSession(
            spotId = SpotId("nordstrand-bay"),
            start = at(SATURDAY, 13),
            end = at(SATURDAY, 17),
            windLow = WindSpeed.knots(17.6),
            windHigh = WindSpeed.knots(22.4),
            askAt = at(SATURDAY, 17),
        )
    private val question = WindQuestionEntity(session, "Nordstrand Bay", BERLIN, WindUnit.KNOTS)

    @Test
    fun `the question reads like the day's card`() {
        val expected = WindQuestionUi(session, "Nordstrand Bay", DayLabel.Today, TimeRange("13:00", "17:00"), 18, 22, WindUnit.KNOTS)

        assertEquals(expected, WindQuestionMapper.map(question, now = at(SATURDAY, 18), riderZone = BERLIN))
    }

    @Test
    fun `a session of an earlier day is named by its weekday`() {
        val later = WindQuestionMapper.map(question, now = at(SUNDAY, 9), riderZone = BERLIN)

        assertEquals(DayLabel.Weekday(DayOfWeek.SATURDAY), later.day)
    }

    @Test
    fun `the hours are the spot's own and the wind is in the rider's unit`() {
        val london = question.copy(spotZone = TimeZone.of("Europe/London"), windUnit = WindUnit.METERS_PER_SECOND)

        val ui = WindQuestionMapper.map(london, now = at(SATURDAY, 18), riderZone = BERLIN)

        assertEquals(TimeRange("12:00", "16:00"), ui.hours)
        assertEquals(9 to 12, ui.windLow to ui.windHigh)
    }
}
