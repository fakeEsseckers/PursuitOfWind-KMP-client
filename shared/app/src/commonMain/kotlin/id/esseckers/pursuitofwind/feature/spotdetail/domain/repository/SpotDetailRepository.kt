package id.esseckers.pursuitofwind.feature.spotdetail.domain.repository

import id.esseckers.pursuitofwind.data.model.AppError
import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.feature.spotdetail.domain.entity.SpotDetailSnapshotEntity
import kotlinx.coroutines.flow.Flow

/** What the spot detail screen needs from the data layer. */
internal interface SpotDetailRepository {
    /** The cached data of [spotId]; emits again whenever any part of it changes. */
    fun snapshot(spotId: SpotId): Flow<SpotDetailSnapshotEntity>

    /**
     * Fetches the forecast of [spotId] into the cache. A spot the cache does not have is looked for among the rider's
     * spots on the server first; when it is not there either, there is no forecast to fetch. Null when it worked; never
     * throws, apart from cancellation.
     */
    suspend fun refresh(spotId: SpotId): AppError?
}
