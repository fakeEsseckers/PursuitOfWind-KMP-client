package id.esseckers.pursuitofwind.feature.windquestion.presentation.mapper

import id.esseckers.pursuitofwind.core.ui.TimeRange
import id.esseckers.pursuitofwind.core.ui.clockTime
import id.esseckers.pursuitofwind.core.ui.dayLabelOf
import id.esseckers.pursuitofwind.core.ui.rounded
import id.esseckers.pursuitofwind.feature.windquestion.domain.entity.WindQuestionEntity
import id.esseckers.pursuitofwind.feature.windquestion.presentation.model.WindQuestionUi
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** Formats a question for display: times where the spot is, "today" where the rider is, as on the day's card. */
internal object WindQuestionMapper {
    fun map(
        question: WindQuestionEntity,
        now: Instant,
        riderZone: TimeZone,
    ): WindQuestionUi =
        with(question) {
            WindQuestionUi(
                session = session,
                spotName = spotName,
                day = dayLabelOf(session.start.toLocalDateTime(spotZone).date, today = now.toLocalDateTime(riderZone).date),
                hours = TimeRange(session.start.clockTime(spotZone), session.end.clockTime(spotZone)),
                windLow = session.windLow.rounded(windUnit),
                windHigh = session.windHigh.rounded(windUnit),
                windUnit = windUnit,
            )
        }
}
