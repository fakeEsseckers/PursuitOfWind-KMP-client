package id.esseckers.pursuitofwind.feature.windquestion.presentation.viewmodel

import androidx.lifecycle.viewModelScope
import id.esseckers.pursuitofwind.core.mvi.MviViewModel
import id.esseckers.pursuitofwind.core.mvi.Reducer
import id.esseckers.pursuitofwind.data.model.PlannedSession
import id.esseckers.pursuitofwind.data.model.WindAnswer
import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.feature.windquestion.domain.entity.WindQuestionEntity
import id.esseckers.pursuitofwind.feature.windquestion.domain.repository.WindQuestionRepository
import id.esseckers.pursuitofwind.feature.windquestion.presentation.mapper.WindQuestionMapper
import id.esseckers.pursuitofwind.feature.windquestion.presentation.model.WindQuestionIntent
import id.esseckers.pursuitofwind.feature.windquestion.presentation.model.WindQuestionState
import id.esseckers.pursuitofwind.feature.windquestion.presentation.model.WindQuestionUi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Asks the rider how the wind was, once a session the app recommended is over. It lives as long as the app's window, not a
 * screen, and [bind] runs each time the rider opens the app: only then is a question looked for, so none appears while
 * they are doing something. One that waits for its screen goes if its spot or the account is deleted meanwhile. Answers
 * that did not reach the server go out as the app is opened too.
 */
internal class WindQuestionViewModel(
    private val repository: WindQuestionRepository,
    private val clock: Clock,
    private val riderZone: () -> TimeZone,
) : MviViewModel<WindQuestionState, WindQuestionIntent, WindQuestionResult, Nothing>(WindQuestionState(), WindQuestionReducer) {
    override fun onIntent(intent: WindQuestionIntent) {
        when (intent) {
            is WindQuestionIntent.Answer -> answer(intent.answer)
            WindQuestionIntent.Later -> dispatchResult(WindQuestionResult.Closed)
        }
    }

    /**
     * The rider opened the way to [spotId] or shared it, from the day [date] (local to the spot) or from the spot itself:
     * they mean to ride there.
     */
    fun onPlanned(
        spotId: SpotId,
        date: LocalDate?,
    ) {
        viewModelScope.launch { repository.plan(spotId, date) }
    }

    override fun bind(): Flow<WindQuestionResult> =
        channelFlow {
            val question = repository.due()
            send(WindQuestionResult.Opened(question, clock.now(), riderZone()))
            launch { repository.sendAnswers() }
            if (question != null) {
                repository.isOpen(question.session).filterNot { it }.collect { send(WindQuestionResult.Closed) }
            }
        }

    /** The question closes at once: a second tap has nothing left to answer. */
    private fun answer(answer: WindAnswer) {
        val session = currentState.question?.session ?: return
        dispatchResult(WindQuestionResult.Answered(session))
        viewModelScope.launch { repository.answer(session, answer) }
    }
}

/** What happened, as the reducer sees it. */
internal sealed interface WindQuestionResult {
    /** The rider opened the app at [now] in [riderZone], with [question] due; null when there is none. */
    data class Opened(
        val question: WindQuestionEntity?,
        val now: Instant,
        val riderZone: TimeZone,
    ) : WindQuestionResult

    /** The rider said how the wind was in [session]. */
    data class Answered(
        val session: PlannedSession,
    ) : WindQuestionResult

    /** The rider put the question off, or there is nothing to ask about any more. */
    data object Closed : WindQuestionResult
}

internal object WindQuestionReducer : Reducer<WindQuestionState, WindQuestionResult> {
    override fun reduce(
        state: WindQuestionState,
        result: WindQuestionResult,
    ): WindQuestionState =
        when (result) {
            is WindQuestionResult.Opened -> {
                state.copy(
                    question = result.question?.takeIf { it.session != state.answered }?.let { map(it, result) },
                )
            }

            is WindQuestionResult.Answered -> {
                state.copy(question = null, answered = result.session)
            }

            WindQuestionResult.Closed -> {
                state.copy(question = null)
            }
        }

    private fun map(
        question: WindQuestionEntity,
        opened: WindQuestionResult.Opened,
    ): WindQuestionUi = WindQuestionMapper.map(question, opened.now, opened.riderZone)
}
