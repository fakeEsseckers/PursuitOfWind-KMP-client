package id.esseckers.pursuitofwind.feature.windquestion.presentation.viewmodel

import id.esseckers.pursuitofwind.data.model.PlannedSession
import id.esseckers.pursuitofwind.data.model.WindUnit
import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.engine.model.WindSpeed
import id.esseckers.pursuitofwind.feature.today.BERLIN
import id.esseckers.pursuitofwind.feature.today.SATURDAY
import id.esseckers.pursuitofwind.feature.today.at
import id.esseckers.pursuitofwind.feature.windquestion.domain.entity.WindQuestionEntity
import id.esseckers.pursuitofwind.feature.windquestion.presentation.model.WindQuestionState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WindQuestionReducerTest {
    private val session =
        PlannedSession(
            spotId = SpotId("nordstrand-bay"),
            start = at(SATURDAY, 13),
            end = at(SATURDAY, 17),
            windLow = WindSpeed.knots(18.0),
            windHigh = WindSpeed.knots(22.0),
            askAt = at(SATURDAY, 17),
        )
    private val elsewhere = session.copy(spotId = SpotId("salt-lagoon"))

    private fun reduce(vararg results: WindQuestionResult): WindQuestionState =
        results.fold(WindQuestionState(), WindQuestionReducer::reduce)

    private fun openedWith(session: PlannedSession?) =
        WindQuestionResult.Opened(
            question = session?.let { WindQuestionEntity(it, "Nordstrand Bay", BERLIN, WindUnit.KNOTS) },
            now = at(SATURDAY, 21),
            riderZone = BERLIN,
        )

    @Test
    fun `a session answered while the app was looking for a question is not asked about again and another one is`() {
        // The dialog was open when the rider left. Back again, they answer before the app has read what is due.
        val answered = arrayOf(openedWith(session), WindQuestionResult.Answered(session))

        assertNull(reduce(*answered, openedWith(session)).question)
        assertEquals(elsewhere, reduce(*answered, openedWith(elsewhere)).question?.session)
    }

    @Test
    fun `a question put off is asked again and one no longer due goes`() {
        assertNull(reduce(openedWith(session), WindQuestionResult.Closed).question)
        assertEquals(session, reduce(openedWith(session), WindQuestionResult.Closed, openedWith(session)).question?.session)
        assertNull(reduce(openedWith(session), openedWith(null)).question)
    }
}
