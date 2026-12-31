package id.esseckers.pursuitofwind.feature.windquestion.domain.entity

import id.esseckers.pursuitofwind.data.model.PlannedSession
import id.esseckers.pursuitofwind.data.model.WindUnit
import kotlinx.datetime.TimeZone

/** A question that is due: the [session], the spot it was at, and the unit the rider reads the wind in. */
internal data class WindQuestionEntity(
    val session: PlannedSession,
    val spotName: String,
    val spotZone: TimeZone,
    val windUnit: WindUnit,
)
