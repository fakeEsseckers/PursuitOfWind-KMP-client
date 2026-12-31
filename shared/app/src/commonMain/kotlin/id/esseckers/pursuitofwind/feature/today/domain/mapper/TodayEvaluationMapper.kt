package id.esseckers.pursuitofwind.feature.today.domain.mapper

import id.esseckers.pursuitofwind.core.domain.mapper.DAYS_DECIDED
import id.esseckers.pursuitofwind.core.domain.mapper.DayDecisionsMapper
import id.esseckers.pursuitofwind.core.domain.mapper.RidingWindMapper
import id.esseckers.pursuitofwind.data.model.Profile
import id.esseckers.pursuitofwind.engine.model.DayDecision
import id.esseckers.pursuitofwind.engine.model.SpotForecast
import id.esseckers.pursuitofwind.feature.today.domain.entity.DayEvaluationEntity
import id.esseckers.pursuitofwind.feature.today.domain.entity.SpotForecastEntity
import kotlinx.datetime.TimeZone
import kotlin.time.Instant

/** Today and the next two days. */
internal const val DAYS_SHOWN = DAYS_DECIDED

/** The engine's answer for Today over the spots' cached forecasts. */
internal object TodayEvaluationMapper {
    /** The days from the rider's today in [riderZone] on, at most [days] of them ([DayDecisionsMapper]). */
    fun evaluate(
        profile: Profile,
        spots: List<SpotForecastEntity>,
        now: Instant,
        riderZone: TimeZone,
        days: Int = DAYS_SHOWN,
    ): List<DayEvaluationEntity> {
        val configs = spots.associate { it.spot.id to it.spot.toSpotConfig() }
        val hours = spots.associate { it.spot.id to it.hours }
        val forecasts = configs.map { (id, config) -> SpotForecast(config, hours.getValue(id)) }
        return DayDecisionsMapper
            .decide(forecasts, profile.rider, now, riderZone, days)
            .map { decision ->
                when (decision) {
                    is DayDecision.Go -> {
                        val wind =
                            RidingWindMapper.meanWinds(
                                decision.window,
                                configs.getValue(decision.window.spotId),
                                hours.getValue(decision.window.spotId),
                                profile.rider,
                            )
                        DayEvaluationEntity(decision, wind.minOrNull(), wind.maxOrNull())
                    }

                    is DayDecision.NoGo -> {
                        DayEvaluationEntity(decision)
                    }
                }
            }
    }
}
