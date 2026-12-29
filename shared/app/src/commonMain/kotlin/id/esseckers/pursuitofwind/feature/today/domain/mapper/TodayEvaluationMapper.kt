package id.esseckers.pursuitofwind.feature.today.domain.mapper

import id.esseckers.pursuitofwind.core.domain.mapper.DAYS_DECIDED
import id.esseckers.pursuitofwind.core.domain.mapper.DayDecisionsMapper
import id.esseckers.pursuitofwind.data.model.Profile
import id.esseckers.pursuitofwind.engine.DecisionEngine
import id.esseckers.pursuitofwind.engine.model.DayDecision
import id.esseckers.pursuitofwind.engine.model.ForecastHour
import id.esseckers.pursuitofwind.engine.model.SessionWindow
import id.esseckers.pursuitofwind.engine.model.SpotConfig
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
                            ridingWind(
                                decision.window,
                                configs.getValue(decision.window.spotId),
                                hours.getValue(decision.window.spotId),
                                profile,
                            )
                        DayEvaluationEntity(decision, wind.minOrNull(), wind.maxOrNull())
                    }

                    is DayDecision.NoGo -> {
                        DayEvaluationEntity(decision)
                    }
                }
            }
    }

    /** The consensus mean wind of each hour the rider can actually ride in [window]: from the arrival to its end. */
    private fun ridingWind(
        window: SessionWindow,
        config: SpotConfig,
        hours: List<ForecastHour>,
        profile: Profile,
    ) = hours
        .filter { window.hasRidingIn(it.start) }
        .map { DecisionEngine.evaluateHour(it, profile.rider, config).wind.mean }
}
