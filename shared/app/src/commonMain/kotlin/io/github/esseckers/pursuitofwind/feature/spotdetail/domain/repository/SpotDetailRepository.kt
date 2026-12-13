package io.github.esseckers.pursuitofwind.feature.spotdetail.domain.repository

import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spotdetail.domain.entity.SpotDetailSnapshotEntity
import kotlinx.coroutines.flow.Flow
import kotlin.time.Duration

/** What the spot detail screen needs from the data layer. */
internal interface SpotDetailRepository {
    /** The cached data of [spotId]; emits again whenever any part of it changes. */
    fun snapshot(spotId: SpotId): Flow<SpotDetailSnapshotEntity>

    /**
     * Fetches the forecast of [spotId] into the cache. A spot the cache does not know is looked up in the catalog first
     * (fetched when it is older than a few minutes), and when the catalog does not know it either, there is no forecast
     * to fetch. Null when it worked; never throws, apart from cancellation.
     */
    suspend fun refresh(spotId: SpotId): AppError?

    /** Follows [spotId] as a favorite with the given [drive]. Null when it worked; runs to its end even when the screen is left. */
    suspend fun follow(
        spotId: SpotId,
        drive: Duration,
    ): AppError?
}
