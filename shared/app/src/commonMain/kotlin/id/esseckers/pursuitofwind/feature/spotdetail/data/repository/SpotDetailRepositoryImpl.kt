package id.esseckers.pursuitofwind.feature.spotdetail.data.repository

import id.esseckers.pursuitofwind.data.model.AppError
import id.esseckers.pursuitofwind.data.model.Cached
import id.esseckers.pursuitofwind.data.model.errorOrNull
import id.esseckers.pursuitofwind.data.repository.ForecastRepository
import id.esseckers.pursuitofwind.data.repository.ProfileRepository
import id.esseckers.pursuitofwind.data.repository.SpotRepository
import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.feature.spotdetail.domain.entity.SpotDetailSnapshotEntity
import id.esseckers.pursuitofwind.feature.spotdetail.domain.repository.SpotDetailRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** [SpotDetailRepository] over the shared repositories, which stay the single source of truth. */
internal class SpotDetailRepositoryImpl(
    private val profiles: ProfileRepository,
    private val spots: SpotRepository,
    private val forecasts: ForecastRepository,
) : SpotDetailRepository {
    override fun snapshot(spotId: SpotId): Flow<SpotDetailSnapshotEntity> =
        combine(
            profiles.profile,
            spots.spots.map { cached -> Cached(cached.value.firstOrNull { it.id == spotId }, cached.updatedAt) }.distinctUntilChanged(),
            forecasts.forecast(spotId),
            ::SpotDetailSnapshotEntity,
        )

    override suspend fun refresh(spotId: SpotId): AppError? {
        val error = if (isCached(spotId)) null else spots.refresh().errorOrNull()
        // Not one of the rider's spots: there is no forecast to ask for.
        return if (isCached(spotId)) forecasts.refresh(spotId).errorOrNull() else error
    }

    private suspend fun isCached(spotId: SpotId): Boolean =
        spots.spots
            .first()
            .value
            .any { it.id == spotId }
}
