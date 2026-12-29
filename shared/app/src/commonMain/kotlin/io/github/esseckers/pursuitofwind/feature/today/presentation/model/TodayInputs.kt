package io.github.esseckers.pursuitofwind.feature.today.presentation.model

import io.github.esseckers.pursuitofwind.core.refresh.RefreshStatus
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.today.domain.entity.TodaySnapshotEntity
import kotlin.time.Instant

/**
 * What [TodayState] is computed from: the cached [snapshot], the time [now], and how the refresh is going. [snapshot]
 * and [now] are null until they first arrive. [refreshedSpots] are the spots the latest refresh was for, each
 * with the place it was at, so a spot added or moved since then is fetched at once.
 */
internal data class TodayInputs(
    val snapshot: TodaySnapshotEntity? = null,
    val now: Instant? = null,
    val refresh: RefreshStatus = RefreshStatus(),
    val refreshedSpots: Map<SpotId, GeoPoint> = emptyMap(),
)
