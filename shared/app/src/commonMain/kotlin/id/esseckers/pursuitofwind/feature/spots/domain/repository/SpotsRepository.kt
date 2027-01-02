package id.esseckers.pursuitofwind.feature.spots.domain.repository

import id.esseckers.pursuitofwind.data.model.AppError
import id.esseckers.pursuitofwind.data.model.Cached
import id.esseckers.pursuitofwind.data.model.ForecastChoice
import id.esseckers.pursuitofwind.data.model.Outcome
import id.esseckers.pursuitofwind.data.model.Spot
import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.feature.spots.domain.entity.RemovedSpot
import id.esseckers.pursuitofwind.feature.spots.domain.entity.SpotForecastsEntity
import kotlinx.coroutines.flow.Flow
import kotlin.time.Duration

/**
 * The rider's spots, and changing them. The cache is the source of truth; calls return their error and never throw,
 * apart from cancellation.
 *
 * Writes to the server (a save, a removal, a restore) run one at a time in the order they were asked for. Every write
 * finishes even when its caller is cancelled, so a change the rider made is not lost when they leave the tab.
 */
internal interface SpotsRepository {
    /** The spots by name, as cached, and which of them the rider left out of the forecast; emits again on every change. */
    val spots: Flow<ForecastChoice>

    /** The cached forecasts of all the spots, in the daily forecast or not; emits again on every change. */
    val forecasts: Flow<SpotForecastsEntity>

    /** What [spots] gave last, there at once for the first frame of the tab; null while [follow] has not read them. */
    val latest: ForecastChoice?

    /** Keeps [latest] current until cancelled. Runs as long as the app. */
    suspend fun follow()

    /** Fetches the spots; null when it worked. */
    suspend fun refresh(): AppError?

    /**
     * Saves the [wanted] drive to [spotId] until the server has its latest value. [wanted] is asked again after each
     * request, so changes made meanwhile go out together in one more request; null stops the save (the spot is being
     * removed). Gives the spots as cached once saved, null if the cache cannot be read.
     */
    suspend fun saveDrive(
        spotId: SpotId,
        wanted: () -> Duration?,
    ): Outcome<Cached<List<Spot>>?>

    /** Takes [spotId] into the daily forecast or out of it; null when it worked. */
    suspend fun setInForecast(
        spotId: SpotId,
        inForecast: Boolean,
    ): AppError?

    /** Deletes [spotId]. Gives the spots as cached afterwards, null if the cache cannot be read. */
    suspend fun remove(spotId: SpotId): Outcome<Cached<List<Spot>>?>

    /**
     * Adds the [removed] spot again as it was. A deleted spot is gone for good, so this is a new one, with an id of its
     * own; the session windows the rider was told about at the old one count as announced at this one. Gives the spots as
     * cached afterwards, null if the cache cannot be read.
     */
    suspend fun restore(removed: RemovedSpot): Outcome<Cached<List<Spot>>?>
}
