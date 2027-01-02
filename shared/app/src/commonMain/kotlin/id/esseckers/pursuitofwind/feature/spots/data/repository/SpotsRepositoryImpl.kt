package id.esseckers.pursuitofwind.feature.spots.data.repository

import id.esseckers.pursuitofwind.core.readAgainAfterFailure
import id.esseckers.pursuitofwind.data.model.AppError
import id.esseckers.pursuitofwind.data.model.Cached
import id.esseckers.pursuitofwind.data.model.ForecastChoice
import id.esseckers.pursuitofwind.data.model.Outcome
import id.esseckers.pursuitofwind.data.model.Spot
import id.esseckers.pursuitofwind.data.model.errorOrNull
import id.esseckers.pursuitofwind.data.model.outcomeOf
import id.esseckers.pursuitofwind.data.model.valueOrNull
import id.esseckers.pursuitofwind.data.repository.ForecastRepository
import id.esseckers.pursuitofwind.data.repository.ProfileRepository
import id.esseckers.pursuitofwind.data.repository.SpotRepository
import id.esseckers.pursuitofwind.data.repository.WindowAlertsRepository
import id.esseckers.pursuitofwind.engine.model.SpotForecast
import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.feature.spots.domain.entity.RemovedSpot
import id.esseckers.pursuitofwind.feature.spots.domain.entity.SpotForecastsEntity
import id.esseckers.pursuitofwind.feature.spots.domain.repository.SpotsRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.Duration

/**
 * [SpotsRepository] over the shared [SpotRepository], which stays the single source of truth. One instance serves the
 * app, so its writes keep their order across screens and survive the screen that asked for them.
 */
internal class SpotsRepositoryImpl(
    private val shared: SpotRepository,
    private val profiles: ProfileRepository,
    private val cachedForecasts: ForecastRepository,
    private val alerts: WindowAlertsRepository,
) : SpotsRepository {
    /** One write at a time, in the order asked for: the lock is fair, and a write takes it before it suspends. */
    private val writes = Mutex()

    private val read = MutableStateFlow<ForecastChoice?>(null)

    override val spots: Flow<ForecastChoice> = shared.forecastChoice

    @OptIn(ExperimentalCoroutinesApi::class)
    override val forecasts: Flow<SpotForecastsEntity> =
        shared.spots
            .map { it.value }
            .distinctUntilChanged()
            .flatMapLatest { spots ->
                combine(profiles.profile, cachedForecasts.forecastsOf(spots.map { it.id })) { profile, forecasts ->
                    SpotForecastsEntity(
                        profile = profile.value,
                        spots =
                            spots.map { spot ->
                                val (hours, updatedAt) = forecasts.getValue(spot.id)
                                Cached(SpotForecast(spot.toSpotConfig(), hours), updatedAt)
                            },
                    )
                }
            }

    override val latest: ForecastChoice? get() = read.value

    /** Nothing is better than spots that may be gone: a failed read empties [latest], and the next one fills it again. */
    override suspend fun follow() = spots.readAgainAfterFailure("Spots") { read.value = null }.collect { read.value = it }

    override suspend fun refresh(): AppError? = shared.refresh().errorOrNull()

    override suspend fun saveDrive(
        spotId: SpotId,
        wanted: () -> Duration?,
    ): Outcome<Cached<List<Spot>>?> =
        write {
            var sent: Duration? = null
            var next = wanted()
            var error: AppError? = null
            var saved: Cached<List<Spot>>? = null
            while (next != null && next != sent && error == null) {
                error = send(spotId, next)
                sent = next
                // Read before asking again, so a change made while reading is still sent.
                if (error == null) saved = current()
                next = wanted()
            }
            error?.let { Outcome.Failure(it) } ?: Outcome.Success(saved)
        }

    /** Kept on the phone, so it does not wait for the writes to the server. */
    override suspend fun setInForecast(
        spotId: SpotId,
        inForecast: Boolean,
    ): AppError? = withContext(NonCancellable) { shared.setInForecast(spotId, inForecast).errorOrNull() }

    override suspend fun remove(spotId: SpotId): Outcome<Cached<List<Spot>>?> =
        write {
            when (val removed = shared.remove(spotId)) {
                is Outcome.Success -> Outcome.Success(current())
                is Outcome.Failure -> removed
            }
        }

    override suspend fun restore(removed: RemovedSpot): Outcome<Cached<List<Spot>>?> =
        write {
            val spot = removed.spot
            when (val added = shared.addAgain(spot, removed.inForecast)) {
                is Outcome.Success -> {
                    // Best effort: without it the rider hears about a window they know once more.
                    alerts.moveNotified(from = spot.id, to = added.value.id)
                    Outcome.Success(current())
                }

                is Outcome.Failure -> {
                    added
                }
            }
        }

    /** Sends the new [drive]. A spot that is gone, deleted on another device, has none to change. */
    private suspend fun send(
        spotId: SpotId,
        drive: Duration,
    ): AppError? = shared.change(spotId) { it.copy(drive = drive) }.errorOrNull()

    /** Runs [block] after the writes asked for before it, and to its end even when the caller is cancelled. */
    private suspend fun <T> write(block: suspend () -> T): T = withContext(NonCancellable) { writes.withLock { block() } }

    /**
     * The spots as cached right now, so read after a write they show it. Null when the cache cannot be read (the data
     * layer logs why): the tab goes on with what the cache emits.
     */
    private suspend fun current(): Cached<List<Spot>>? = outcomeOf { shared.spots.first() }.valueOrNull()
}
