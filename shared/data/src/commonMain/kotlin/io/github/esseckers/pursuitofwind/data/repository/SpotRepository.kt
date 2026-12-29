package io.github.esseckers.pursuitofwind.data.repository

import androidx.room3.withWriteTransaction
import io.github.esseckers.pursuitofwind.contract.CreateSpotRequestDto
import io.github.esseckers.pursuitofwind.contract.GeoPointDto
import io.github.esseckers.pursuitofwind.contract.SpotDto
import io.github.esseckers.pursuitofwind.contract.SpotUpdateDto
import io.github.esseckers.pursuitofwind.data.internal.local.LocalSettings
import io.github.esseckers.pursuitofwind.data.internal.local.PursuitOfWindDatabase
import io.github.esseckers.pursuitofwind.data.internal.local.SpotEntity
import io.github.esseckers.pursuitofwind.data.internal.local.SyncKeys
import io.github.esseckers.pursuitofwind.data.internal.local.cacheAnswer
import io.github.esseckers.pursuitofwind.data.internal.local.cached
import io.github.esseckers.pursuitofwind.data.internal.local.markUpdated
import io.github.esseckers.pursuitofwind.data.internal.mapping.toEntity
import io.github.esseckers.pursuitofwind.data.internal.mapping.toSpot
import io.github.esseckers.pursuitofwind.data.internal.mapping.validEntities
import io.github.esseckers.pursuitofwind.data.internal.network.ApiException
import io.github.esseckers.pursuitofwind.data.internal.network.PursuitOfWindApi
import io.github.esseckers.pursuitofwind.data.internal.network.outcome
import io.github.esseckers.pursuitofwind.data.internal.newIdempotencyKey
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.Cached
import io.github.esseckers.pursuitofwind.data.model.ForecastChoice
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.data.model.Outcome
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.engine.model.Bearing
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Duration

/** The rider's own spots. Reads come from the cache; [refresh] updates it. */
public class SpotRepository internal constructor(
    private val api: PursuitOfWindApi,
    private val database: PursuitOfWindDatabase,
    private val settings: LocalSettings,
    private val clock: Clock,
) {
    private val spotRows = database.spots()
    private val sync = database.syncState()

    /**
     * One change to the spots at a time, request and cache write together. [refresh] replaces them all with the server's
     * list, so a refresh answered before a change but written after it would undo it: take an added spot away, or bring
     * a deleted one back.
     */
    private val changes = Mutex()

    /** Every spot of the rider, by name. */
    public val spots: Flow<Cached<List<Spot>>> = sync.cached(SyncKeys.SPOTS, spotRows.spots().map { list -> list.map { it.toSpot() } })

    /** The spots with the rider's choice of which ones get an answer every day ([setInForecast]), kept on this phone (ADR 0024). */
    public val forecastChoice: Flow<ForecastChoice> = combine(spots, settings.spotsLeftOut, ::ForecastChoice).distinctUntilChanged()

    /** Takes [spotId] into the daily forecast or out of it. A new spot is in it. */
    public suspend fun setInForecast(
        spotId: SpotId,
        inForecast: Boolean,
    ): Outcome<Unit> = outcome { settings.saveLeftOut(spotId, leftOut = !inForecast) }

    /** Replaces the cached spots with the server's; the forecasts of spots that are gone or moved go too. */
    public suspend fun refresh(): Outcome<Unit> =
        outcome {
            changes.withLock {
                val fetched = validEntities(api.spots().items)
                database.withWriteTransaction {
                    dropForecastsOfMoved(fetched)
                    spotRows.deleteAll()
                    spotRows.upsert(fetched)
                    dropForecastsWithoutSpot()
                    sync.markUpdated(SyncKeys.SPOTS, clock.now())
                }
            }
        }

    /**
     * Adds a spot at [location] whose open water lies towards [water], [drive] from home. The server works out its
     * sectors from [water] and its time zone from [location]; it takes [timeZone], the phone's, only when it cannot. A
     * phone set to a fixed offset is in no region, and says UTC. The new spot is in the daily forecast.
     */
    public suspend fun add(
        name: String,
        location: GeoPoint,
        water: Bearing,
        drive: Duration,
        timeZone: TimeZone,
    ): Outcome<Spot> = create(newSpot(name, location, water, drive, timeZone), inForecast = true)

    /** Adds a deleted [spot] again, as it was and under a new id: into the daily forecast only when it was [inForecast]. */
    public suspend fun addAgain(
        spot: Spot,
        inForecast: Boolean,
    ): Outcome<Spot> = create(newSpot(spot.name, spot.location, spot.water, spot.drive, spot.timeZone), inForecast)

    private suspend fun create(
        request: CreateSpotRequestDto,
        inForecast: Boolean,
    ): Outcome<Spot> =
        outcome {
            changes.withLock {
                val added = api.createSpot(request, newIdempotencyKey())
                // Before the spot is cached, so that no forecast is fetched for one that is left out.
                if (!inForecast) cacheAnswer { settings.saveLeftOut(SpotId(added.id), leftOut = true) }
                cacheSpot(added)
            }
        }

    /**
     * Renames or moves [spotId], turns its water or changes the drive: [edit] gets the spot as cached and gives what it
     * should be. A change sends the whole spot, so [edit] runs when it is this change's turn, on what the changes before
     * it left: one that only sets the drive never brings an old name or place back. One that moved has no cached
     * forecast until it is fetched for the new place.
     *
     * Null when the rider has no such spot here any more, and nothing is sent. One deleted on another device is
     * [AppError.Rejected] with `404`.
     */
    public suspend fun change(
        spotId: SpotId,
        edit: (Spot) -> Spot,
    ): Outcome<Spot?> =
        outcome {
            changes.withLock {
                spotRows.spot(spotId.value)?.let { cached ->
                    val spot = edit(cached.toSpot())
                    val update = SpotUpdateDto(spot.name, spot.location.toDto(), spot.water.degrees, spot.drive.inWholeMinutes.toInt())
                    cacheSpot(api.updateSpot(spotId.value, update, newIdempotencyKey()))
                }
            }
        }

    /**
     * Deletes [spotId] and its forecast, on the server and here. A spot the server no longer has is deleted already, so
     * that succeeds too. There is no undo: [addAgain] makes a new spot, under a new id.
     */
    public suspend fun remove(spotId: SpotId): Outcome<Unit> =
        outcome {
            changes.withLock {
                try {
                    api.deleteSpot(spotId.value, newIdempotencyKey())
                } catch (e: ApiException) {
                    if (e.status != NOT_FOUND) throw e
                }
                cacheAnswer {
                    database.withWriteTransaction {
                        spotRows.delete(spotId.value)
                        dropForecastsWithoutSpot()
                    }
                }
                cacheAnswer { settings.saveLeftOut(spotId, leftOut = false) }
            }
        }

    /** A forecast is for a place: what is cached for a spot that lies elsewhere in [saved] is not about it any more. */
    private suspend fun dropForecastsOfMoved(saved: List<SpotEntity>) {
        val cached = spotRows.all().associateBy { it.id }
        saved
            .filter { spot -> cached[spot.id]?.let { it.latitude != spot.latitude || it.longitude != spot.longitude } == true }
            .forEach {
                database.forecasts().deleteSpot(it.id)
                sync.delete(SyncKeys.forecast(it.id))
            }
    }

    private suspend fun dropForecastsWithoutSpot() {
        database.forecasts().deleteWithoutSpot()
        sync.deleteForecastsWithoutSpot()
    }

    /**
     * Caches [saved] as the server answered; the answer stands even when the cache cannot be written. A spot this device
     * cannot read (sectors that are none) fails as [AppError.Unknown], as it would be left out of any list of spots,
     * though the server keeps it.
     */
    private suspend fun cacheSpot(saved: SpotDto): Spot {
        val entity = saved.toEntity()
        cacheAnswer {
            database.withWriteTransaction {
                dropForecastsOfMoved(listOf(entity))
                spotRows.upsert(listOf(entity))
            }
        }
        return entity.toSpot()
    }

    private companion object {
        const val NOT_FOUND = 404
    }
}

private fun newSpot(
    name: String,
    location: GeoPoint,
    water: Bearing,
    drive: Duration,
    timeZone: TimeZone,
): CreateSpotRequestDto {
    val zone = if (timeZone.isRegion()) timeZone else TimeZone.UTC
    return CreateSpotRequestDto(name, location.toDto(), water.degrees, drive.inWholeMinutes.toInt(), zone.id)
}

private fun GeoPoint.toDto(): GeoPointDto = GeoPointDto(latitude, longitude)

/** Whether this is a place's zone (`Europe/Berlin`) and not an offset, also not one written as a zone (`Etc/GMT-2`). */
private fun TimeZone.isRegion(): Boolean = '/' in id && !id.startsWith("Etc/")
