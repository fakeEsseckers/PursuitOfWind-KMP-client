package id.esseckers.pursuitofwind.data.repository

import id.esseckers.pursuitofwind.data.internal.local.LocalSettings
import id.esseckers.pursuitofwind.data.internal.mapping.UnsentWindReport
import id.esseckers.pursuitofwind.data.internal.mapping.toReport
import id.esseckers.pursuitofwind.data.internal.network.PursuitOfWindApi
import id.esseckers.pursuitofwind.data.internal.network.outcome
import id.esseckers.pursuitofwind.data.internal.newIdempotencyKey
import id.esseckers.pursuitofwind.data.model.AppError
import id.esseckers.pursuitofwind.data.model.Outcome
import id.esseckers.pursuitofwind.data.model.PlannedSession
import id.esseckers.pursuitofwind.data.model.WindAnswer
import id.esseckers.pursuitofwind.data.model.errorOrNull
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/**
 * How the wind was against the forecast, in the rider's words (ADR 0025): the sessions to ask about, and the answers. Both
 * are kept on the phone, so a question outlives the app and an answer given without a connection reaches the server
 * later. They belong to the user and go when another user's data replaces the cache.
 */
public class WindReportRepository internal constructor(
    private val api: PursuitOfWindApi,
    private val settings: LocalSettings,
    private val clock: Clock,
) {
    /** The sessions kept to ask the rider about, whether they are over or not, as they change. */
    public val planned: Flow<List<PlannedSession>> = settings.plannedSessions

    /** One sending at a time: two would send the same answer. */
    private val sending = Mutex()

    /**
     * Keeps [session] to ask about it later. It replaces one at the same spot that shares its time: a newer forecast
     * moves a window, and the rider still sets out for one session. Sessions too old to ask about go.
     */
    public suspend fun plan(session: PlannedSession): Outcome<Unit> =
        outcome {
            val now = clock.now()
            settings.updatePlannedSessions { planned ->
                planned.filterNot { it.isOver(now) || (it.spotId == session.spotId && it.overlaps(session)) } + session
            }
        }

    /** The sessions the rider can be asked about now, the one that was due first at the head. */
    public suspend fun due(): Outcome<List<PlannedSession>> =
        outcome {
            val now = clock.now()
            planned.first().filter { it.askAt <= now && !it.isOver(now) }.sortedBy { it.askAt }
        }

    /**
     * Keeps the rider's [answer] about [session] and sends it. The rider is not asked about it again, nor, if they rode,
     * about another session at the same time: they were not there. The answer is safe once it is kept; the outcome is
     * whether it was.
     */
    public suspend fun answer(
        session: PlannedSession,
        answer: WindAnswer,
    ): Outcome<Unit> {
        val kept =
            outcome {
                settings.answerPlannedSession(UnsentWindReport(session.spotId, newIdempotencyKey(), session.toReport(answer))) { planned ->
                    planned.filterNot { it == session || (answer != WindAnswer.DID_NOT_RIDE && it.overlaps(session)) }
                }
            }
        if (kept is Outcome.Success) sendAnswers()
        return kept
    }

    /**
     * Sends the answers the server has not confirmed yet, oldest first. An answer the server refuses (its spot is gone)
     * is dropped, and so is one that is still here after [SEND_WITHIN]. One the server fails on stays for the next call
     * and does not hold up the others; without a connection all of them stay.
     */
    public suspend fun sendAnswers(): Outcome<Unit> =
        sending.withLock {
            outcome {
                for (unsent in settings.unsentWindReports()) {
                    val error = if (unsent.isTooOld()) null else send(unsent)
                    if (error == null || error is AppError.Rejected) {
                        settings.removeUnsentWindReport(unsent.key)
                    } else if (error == AppError.Network || error == AppError.Unauthorized) {
                        break
                    }
                }
            }
        }

    private suspend fun send(unsent: UnsentWindReport): AppError? =
        outcome { api.reportWind(unsent.spotId.value, unsent.report, unsent.key) }.errorOrNull()

    private fun UnsentWindReport.isTooOld(): Boolean = clock.now() >= report.windowEnd + SEND_WITHIN

    private fun PlannedSession.isOver(now: Instant): Boolean = now >= end + ASK_WITHIN

    public companion object {
        /** After this long the rider does not remember the wind well enough to compare it. */
        public val ASK_WITHIN: Duration = 3.days

        /** An answer that could not be sent for this long never will be: something about it is wrong. */
        public val SEND_WITHIN: Duration = 30.days
    }
}
