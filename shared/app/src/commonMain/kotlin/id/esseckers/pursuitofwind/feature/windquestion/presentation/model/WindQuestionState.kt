package id.esseckers.pursuitofwind.feature.windquestion.presentation.model

import id.esseckers.pursuitofwind.core.ui.DayLabel
import id.esseckers.pursuitofwind.core.ui.TimeRange
import id.esseckers.pursuitofwind.data.model.PlannedSession
import id.esseckers.pursuitofwind.data.model.WindAnswer
import id.esseckers.pursuitofwind.data.model.WindUnit

/**
 * The MVI state of the question about the wind: the [question] to ask, or null when there is none, and the session the
 * rider [answered] last, which is not asked about again while its answer is being kept.
 */
internal data class WindQuestionState(
    val question: WindQuestionUi? = null,
    val answered: PlannedSession? = null,
)

/**
 * The question as the rider reads it: the spot, the day, the hours they could ride, local to the spot, and the wind the
 * app forecast for them, rounded, in the rider's unit. [session] goes back with the answer.
 */
internal data class WindQuestionUi(
    val session: PlannedSession,
    val spotName: String,
    val day: DayLabel,
    val hours: TimeRange,
    val windLow: Int,
    val windHigh: Int,
    val windUnit: WindUnit,
)

/** What the rider does about the question. */
internal sealed interface WindQuestionIntent {
    data class Answer(
        val answer: WindAnswer,
    ) : WindQuestionIntent

    /** Not now: the question comes back when the app is opened again. */
    data object Later : WindQuestionIntent
}
