package io.github.esseckers.pursuitofwind.feature.spotmap.domain.repository

import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spotmap.domain.entity.SpotFormEntity
import io.github.esseckers.pursuitofwind.feature.spotmap.domain.entity.SpotMapSnapshotEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.TimeZone

/**
 * The rider's spots on the map, adding one and changing one. Cached data is the source of truth; calls return their
 * error and never throw, apart from cancellation. Writes finish even when the screen that asked for them goes away.
 */
internal interface SpotMapRepository {
    /** The cached snapshot; emits again whenever the spots or the profile change. */
    val snapshot: Flow<SpotMapSnapshotEntity>

    /** Fetches the spots; null when it worked. */
    suspend fun refresh(): AppError?

    /** Adds [spot]. [deviceZone] is its time zone unless the server knows better from the place. */
    suspend fun add(
        spot: SpotFormEntity,
        deviceZone: TimeZone,
    ): AppError?

    /** Makes [spotId] what [spot] says: its name, its place, its water and the drive to it. */
    suspend fun change(
        spotId: SpotId,
        spot: SpotFormEntity,
    ): AppError?
}
