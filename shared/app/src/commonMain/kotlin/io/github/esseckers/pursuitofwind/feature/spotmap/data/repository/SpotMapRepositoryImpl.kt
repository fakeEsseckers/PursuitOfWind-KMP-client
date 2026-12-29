package io.github.esseckers.pursuitofwind.feature.spotmap.data.repository

import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.errorOrNull
import io.github.esseckers.pursuitofwind.data.repository.ProfileRepository
import io.github.esseckers.pursuitofwind.data.repository.SpotRepository
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spotmap.domain.entity.SpotFormEntity
import io.github.esseckers.pursuitofwind.feature.spotmap.domain.entity.SpotMapSnapshotEntity
import io.github.esseckers.pursuitofwind.feature.spotmap.domain.repository.SpotMapRepository
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone

/** [SpotMapRepository] over the shared [SpotRepository], which stays the single source of truth. */
internal class SpotMapRepositoryImpl(
    private val spots: SpotRepository,
    profiles: ProfileRepository,
) : SpotMapRepository {
    // One snapshot with the profile in it: nothing is shown before the longest drive is known, or known to be missing.
    override val snapshot: Flow<SpotMapSnapshotEntity> =
        combine(spots.spots, profiles.profile) { cached, profile -> SpotMapSnapshotEntity(cached.value, profile.value?.rider?.maxDrive) }

    override suspend fun refresh(): AppError? = spots.refresh().errorOrNull()

    override suspend fun add(
        spot: SpotFormEntity,
        deviceZone: TimeZone,
    ): AppError? =
        withContext(NonCancellable) {
            spots.add(spot.name, spot.location, spot.water, spot.drive, zoneForServer(deviceZone)).errorOrNull()
        }

    override suspend fun change(
        spotId: SpotId,
        spot: SpotFormEntity,
    ): AppError? = withContext(NonCancellable) { spots.change(spotId, spot.name, spot.location, spot.water, spot.drive).errorOrNull() }

    /** The API takes a region id (`Europe/Berlin`) or UTC; a device set to a fixed offset sends UTC. */
    private fun zoneForServer(zone: TimeZone): TimeZone = if ('/' in zone.id || zone == TimeZone.UTC) zone else TimeZone.UTC
}
