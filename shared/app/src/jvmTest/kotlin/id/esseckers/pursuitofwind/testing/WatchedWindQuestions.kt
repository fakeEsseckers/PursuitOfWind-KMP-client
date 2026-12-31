package id.esseckers.pursuitofwind.testing

import id.esseckers.pursuitofwind.data.model.PlannedSession
import id.esseckers.pursuitofwind.data.model.WindAnswer
import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.feature.windquestion.domain.repository.WindQuestionRepository
import kotlinx.datetime.LocalDate
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The app's own [repository] of the question about the wind, noting what it has finished: nothing on screen tells that a
 * session was kept, or that the app looked for a question and found none.
 */
internal class WatchedWindQuestions(
    private val repository: WindQuestionRepository,
) : WindQuestionRepository by repository {
    private val planned = CopyOnWriteArrayList<Pair<SpotId, LocalDate?>>()
    private val answered = CopyOnWriteArrayList<WindAnswer>()

    /** What the rider set out for, in the order it was kept. */
    val plans: List<Pair<SpotId, LocalDate?>> get() = planned

    /** The answers that were kept, and sent if there was a connection. */
    val answers: List<WindAnswer> get() = answered

    /** How many times the app was opened: it sends what is left after looking for a question. */
    @Volatile
    var openings = 0
        private set

    override suspend fun plan(
        spotId: SpotId,
        date: LocalDate?,
    ) {
        repository.plan(spotId, date)
        planned += spotId to date
    }

    override suspend fun answer(
        session: PlannedSession,
        answer: WindAnswer,
    ) {
        repository.answer(session, answer)
        answered += answer
    }

    override suspend fun sendAnswers() {
        repository.sendAnswers()
        openings++
    }
}
