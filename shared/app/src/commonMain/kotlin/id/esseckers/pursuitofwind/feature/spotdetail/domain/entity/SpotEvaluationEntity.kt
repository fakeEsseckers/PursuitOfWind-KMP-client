package id.esseckers.pursuitofwind.feature.spotdetail.domain.entity

import id.esseckers.pursuitofwind.engine.model.ForecastHour
import id.esseckers.pursuitofwind.engine.model.HourVerdict
import id.esseckers.pursuitofwind.engine.model.SessionWindow
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * One spot's forecast as the engine judges it for the rider: the [hours] to show (oldest first), the [verdicts] of
 * those hours in the same order, the session [windows] found in them, and the spot's time [zone].
 */
internal data class SpotEvaluationEntity(
    val hours: List<ForecastHour>,
    val verdicts: List<HourVerdict>,
    val windows: List<SessionWindow>,
    val zone: TimeZone,
) {
    /** The day the [hours] are of, local to the spot; null without any. */
    val date: LocalDate? get() =
        hours
            .firstOrNull()
            ?.start
            ?.toLocalDateTime(zone)
            ?.date
}
