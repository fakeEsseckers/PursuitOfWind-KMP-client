package io.github.esseckers.pursuitofwind.feature.spotdetail.data.repository

import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.Cached
import io.github.esseckers.pursuitofwind.data.model.errorOrNull
import io.github.esseckers.pursuitofwind.data.repository.ForecastRepository
import io.github.esseckers.pursuitofwind.data.repository.ProfileRepository
import io.github.esseckers.pursuitofwind.data.repository.SpotRepository
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spotdetail.domain.entity.SpotDetailSnapshotEntity
import io.github.esseckers.pursuitofwind.feature.spotdetail.domain.repository.SpotDetailRepository
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlin.time.Duration

/** [SpotDetailRepository] over the shared repositories, which stay the single source of truth. */
internal class SpotDetailRepositoryImpl(
    private val profiles: ProfileRepository,
    private val spots: SpotRepository,
    private val forecasts: ForecastRepository,
) : SpotDetailRepository {
    override fun snapshot(spotId: SpotId): Flow<SpotDetailSnapshotEntity> =
        combine(
            profiles.profile,
            spots.mySpots
                .map { cached ->
                    Cached(cached.value.firstOrNull { it.spot.id == spotId }, cached.updatedAt)
                }.distinctUntilChanged(),
            forecasts.forecast(spotId),
            spots.catalog.map { cached -> Cached(cached.value.firstOrNull { it.id == spotId }, cached.updatedAt) }.distinctUntilChanged(),
        ) { profile, spot, forecast, catalogSpot -> SpotDetailSnapshotEntity(profile, spot, forecast, catalogSpot) }

    override suspend fun refresh(spotId: SpotId): AppError? {
        if (!inCatalog(spotId)) {
            val error = spots.refreshCatalogIfStale().errorOrNull()
            // Not one of the spots anyone added: there is no forecast to ask for.
            if (!inCatalog(spotId)) return error
        }
        return forecasts.refresh(spotId).errorOrNull()
    }

    override suspend fun follow(
        spotId: SpotId,
        drive: Duration,
    ): AppError? = withContext(NonCancellable) { spots.follow(spotId, drive, favorite = true).errorOrNull() }

    private suspend fun inCatalog(spotId: SpotId): Boolean =
        spots.catalog
            .first()
            .value
            .any { it.id == spotId }
}
