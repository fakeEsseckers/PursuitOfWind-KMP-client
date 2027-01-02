package id.esseckers.pursuitofwind.feature.spots.presentation.mapper

import id.esseckers.pursuitofwind.core.map.MapWindUi
import id.esseckers.pursuitofwind.engine.DecisionEngine
import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.feature.spots.domain.entity.SpotForecastsEntity
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** The wind on the small maps of the Spots tab: what the spot's own screen shows for the current hour. */
internal object WindNowMapper {
    /** A morning's forecast still does for the evening of a day without a connection; yesterday's does not. */
    private val OLDEST = 12.hours

    /**
     * The wind at each spot in the hour it is [now]. None for a spot whose cached forecast does not reach it, or was
     * fetched more than [OLDEST] ago: a card has no room to say how old its forecast is, as the spot's own screen does.
     */
    fun map(
        forecasts: SpotForecastsEntity,
        now: Instant,
    ): Map<SpotId, MapWindUi> {
        val profile = forecasts.profile ?: return emptyMap()
        return forecasts.spots
            .filter { (_, updatedAt) -> updatedAt != null && now - updatedAt <= OLDEST }
            .mapNotNull { (forecast) ->
                val (spot, hours) = forecast
                val current = hours.firstOrNull { it.start <= now && now < it.start + 1.hours }
                current?.let {
                    val wind = DecisionEngine.evaluateHour(it, profile.rider, spot).wind
                    spot.id to MapWindUi(from = wind.bearing, speed = wind.mean, unit = profile.windUnit)
                }
            }.toMap()
    }
}
