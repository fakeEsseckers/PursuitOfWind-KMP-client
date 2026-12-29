package io.github.esseckers.pursuitofwind.feature.today.presentation.mapper

import io.github.esseckers.pursuitofwind.core.link.placeLines
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.share_leave_by
import io.github.esseckers.pursuitofwind.core.resources.share_leave_now
import io.github.esseckers.pursuitofwind.core.resources.share_session
import io.github.esseckers.pursuitofwind.core.resources.share_session_no_wind
import io.github.esseckers.pursuitofwind.core.ui.dayLabelText
import io.github.esseckers.pursuitofwind.core.ui.windRangeMessage
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.DayUi
import org.jetbrains.compose.resources.getString

/**
 * What a rider sends to a friend from a GO card: the spot, when to ride, the wind, when they leave, and where it is
 * ([placeLines]). The kite is left out: it is worked out for the rider's own weight and kites, and would be wrong for
 * anyone else.
 */
internal suspend fun sessionMessage(day: DayUi.Go): String {
    val label = dayLabelText(day.label, inSentence = true)
    val session =
        day.wind?.let { wind ->
            getString(
                Res.string.share_session,
                day.spotName,
                label,
                day.window.toString(),
                windRangeMessage(wind.low, wind.high, wind.unit),
            )
        } ?: getString(Res.string.share_session_no_wind, day.spotName, label, day.window.toString())
    val leave = if (day.leaveNow) getString(Res.string.share_leave_now) else getString(Res.string.share_leave_by, day.leaveBy)
    return "$session $leave\n\n${placeLines(day.location)}"
}
