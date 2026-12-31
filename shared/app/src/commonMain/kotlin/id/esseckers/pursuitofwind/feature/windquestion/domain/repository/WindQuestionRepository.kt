package id.esseckers.pursuitofwind.feature.windquestion.domain.repository

import id.esseckers.pursuitofwind.data.model.PlannedSession
import id.esseckers.pursuitofwind.data.model.WindAnswer
import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.feature.windquestion.domain.entity.WindQuestionEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate

/** The sessions the rider set out for, and what they say about the wind there. No call throws, apart from cancellation. */
internal interface WindQuestionRepository {
    /**
     * Keeps the session the app recommends at [spotId] on [date] (local to the spot), or its next one without a date, to
     * ask about it once it is over. Does nothing when the app recommends none.
     */
    suspend fun plan(
        spotId: SpotId,
        date: LocalDate?,
    )

    /** The question to ask now, or null. */
    suspend fun due(): WindQuestionEntity?

    /**
     * Whether [session] is still to be asked about, as that changes: not once it is answered, or its spot or the rider's
     * account is deleted. Does not fail; it says nothing more when the phone's data cannot be read.
     */
    fun isOpen(session: PlannedSession): Flow<Boolean>

    /** Keeps the rider's [answer] about [session] and sends it, now or when there is a connection. */
    suspend fun answer(
        session: PlannedSession,
        answer: WindAnswer,
    )

    /** Sends the answers that did not reach the server yet. */
    suspend fun sendAnswers()
}
