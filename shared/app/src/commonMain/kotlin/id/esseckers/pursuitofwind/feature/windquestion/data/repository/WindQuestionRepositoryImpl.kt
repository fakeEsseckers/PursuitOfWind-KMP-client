package id.esseckers.pursuitofwind.feature.windquestion.data.repository

import co.touchlab.kermit.Logger
import id.esseckers.pursuitofwind.data.model.Outcome
import id.esseckers.pursuitofwind.data.model.PlannedSession
import id.esseckers.pursuitofwind.data.model.WindAnswer
import id.esseckers.pursuitofwind.data.model.errorOrNull
import id.esseckers.pursuitofwind.data.model.outcomeOf
import id.esseckers.pursuitofwind.data.model.valueOrNull
import id.esseckers.pursuitofwind.data.repository.ForecastRepository
import id.esseckers.pursuitofwind.data.repository.ProfileRepository
import id.esseckers.pursuitofwind.data.repository.SpotRepository
import id.esseckers.pursuitofwind.data.repository.WindReportRepository
import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.feature.windquestion.domain.entity.WindQuestionEntity
import id.esseckers.pursuitofwind.feature.windquestion.domain.mapper.PlannedSessionMapper
import id.esseckers.pursuitofwind.feature.windquestion.domain.repository.WindQuestionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDate

/**
 * [WindQuestionRepository] over the app's shared repositories. The window is worked out from what is cached, which is what
 * the rider had on screen; [sessionMapper] gives a new mapper each time, for the moment it is. A failure is logged and
 * costs the rider one question, never the screen they are on.
 */
internal class WindQuestionRepositoryImpl(
    private val profiles: ProfileRepository,
    private val spots: SpotRepository,
    private val forecasts: ForecastRepository,
    private val reports: WindReportRepository,
    private val sessionMapper: () -> PlannedSessionMapper,
) : WindQuestionRepository {
    private val log = Logger.withTag("WindQuestion")

    override suspend fun plan(
        spotId: SpotId,
        date: LocalDate?,
    ) {
        val session = outcomeOf { recommended(spotId, date) }.logged("Working out the session")
        session?.let { reports.plan(it).logged("Keeping the session") }
    }

    override suspend fun due(): WindQuestionEntity? {
        val sessions = reports.due().logged("Reading the sessions").orEmpty()
        return if (sessions.isEmpty()) null else outcomeOf { question(sessions) }.logged("Reading the spots")
    }

    override fun isOpen(session: PlannedSession): Flow<Boolean> =
        combine(reports.planned, spots.spots) { planned, cached -> session in planned && cached.value.any { it.id == session.spotId } }
            .distinctUntilChanged()
            .catch { failure -> log.w(failure) { "Following the session failed" } }

    override suspend fun answer(
        session: PlannedSession,
        answer: WindAnswer,
    ) {
        reports.answer(session, answer).logged("Keeping the answer")
    }

    override suspend fun sendAnswers() {
        reports.sendAnswers().logged("Sending the answers")
    }

    private suspend fun recommended(
        spotId: SpotId,
        date: LocalDate?,
    ): PlannedSession? {
        val profile = profiles.profile.first().value
        val spot =
            spots.spots
                .first()
                .value
                .find { it.id == spotId }
        if (profile == null || spot == null) return null
        val hours = forecasts.forecast(spotId).first().value
        return sessionMapper().map(profile, spot, hours, date)
    }

    /** The first of [sessions] at a spot the rider still has: one they deleted has no name to ask about. */
    private suspend fun question(sessions: List<PlannedSession>): WindQuestionEntity? {
        val unit =
            profiles.profile
                .first()
                .value
                ?.windUnit
        val spotsById =
            spots.spots
                .first()
                .value
                .associateBy { it.id }
        val session = sessions.firstOrNull { it.spotId in spotsById }
        return if (unit == null || session == null) {
            null
        } else {
            spotsById.getValue(session.spotId).let { WindQuestionEntity(session, it.name, it.timeZone, unit) }
        }
    }

    private fun <T> Outcome<T>.logged(what: String): T? {
        errorOrNull()?.let { log.w { "$what failed: $it" } }
        return valueOrNull()
    }
}
