package id.esseckers.pursuitofwind.data.repository

import androidx.room3.withWriteTransaction
import id.esseckers.pursuitofwind.data.internal.local.PursuitOfWindDatabase
import id.esseckers.pursuitofwind.data.internal.local.SyncKeys
import id.esseckers.pursuitofwind.data.internal.local.cached
import id.esseckers.pursuitofwind.data.internal.local.markUpdated
import id.esseckers.pursuitofwind.data.internal.mapping.toEntity
import id.esseckers.pursuitofwind.data.internal.mapping.toForecastHour
import id.esseckers.pursuitofwind.data.internal.network.ApiException
import id.esseckers.pursuitofwind.data.internal.network.PursuitOfWindApi
import id.esseckers.pursuitofwind.data.internal.network.outcome
import id.esseckers.pursuitofwind.data.internal.startOfHour
import id.esseckers.pursuitofwind.data.model.Cached
import id.esseckers.pursuitofwind.data.model.GeoPoint
import id.esseckers.pursuitofwind.data.model.Outcome
import id.esseckers.pursuitofwind.engine.model.ForecastHour
import id.esseckers.pursuitofwind.engine.model.SpotId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlin.time.Clock

/** Hourly forecasts per spot, as engine [ForecastHour]s, so callers pass them to the decision engine unchanged. */
public class ForecastRepository internal constructor(
    private val api: PursuitOfWindApi,
    private val database: PursuitOfWindDatabase,
    private val clock: Clock,
) {
    private val forecasts = database.forecasts()
    private val spots = database.spots()
    private val sync = database.syncState()

    /** The cached hours of [spotId], oldest first. */
    public fun forecast(spotId: SpotId): Flow<Cached<List<ForecastHour>>> =
        sync.cached(SyncKeys.forecast(spotId.value), forecasts.hours(spotId.value).map { list -> list.map { it.toForecastHour() } })

    /** [forecast] of each of [spotIds] together; emits again when one of them changes. */
    public fun forecastsOf(spotIds: List<SpotId>): Flow<Map<SpotId, Cached<List<ForecastHour>>>> =
        if (spotIds.isEmpty()) {
            flowOf(emptyMap())
        } else {
            combine(spotIds.map { id -> forecast(id).map { id to it } }) { it.toMap() }
        }

    /**
     * Replaces the cached forecast of [spotId] with [hours] hours from the start of the current hour. A forecast is for a
     * place: when the spot moved while the server answered, the answer is dropped and the new place's is fetched. For a
     * spot the rider deleted meanwhile there is nothing to fetch, which is no failure.
     */
    public suspend fun refresh(
        spotId: SpotId,
        hours: Int = DEFAULT_HOURS,
    ): Outcome<Unit> =
        outcome {
            var place = placeOf(spotId)
            val known = place != null
            do {
                val asked = place
                val now = clock.now()
                val forecast =
                    try {
                        api.forecast(spotId.value, now.startOfHour(), hours)
                    } catch (e: ApiException) {
                        if (known && e.status == NOT_FOUND && placeOf(spotId) == null) return@outcome
                        throw e
                    }
                database.withWriteTransaction {
                    place = placeOf(spotId)
                    if (place != null && place == asked) {
                        forecasts.deleteSpot(spotId.value)
                        forecasts.upsert(forecast.hours.map { it.toEntity(spotId.value) })
                        sync.markUpdated(SyncKeys.forecast(spotId.value), now)
                    }
                }
            } while (place != null && place != asked)
        }

    /** Where [spotId] lies as cached, null when the rider has no such spot here. */
    private suspend fun placeOf(spotId: SpotId): GeoPoint? = spots.spot(spotId.value)?.let { GeoPoint(it.latitude, it.longitude) }

    public companion object {
        /** Today and the next two days, what the Today screen decides on. */
        public const val DEFAULT_HOURS: Int = 72

        private const val NOT_FOUND = 404
    }
}
