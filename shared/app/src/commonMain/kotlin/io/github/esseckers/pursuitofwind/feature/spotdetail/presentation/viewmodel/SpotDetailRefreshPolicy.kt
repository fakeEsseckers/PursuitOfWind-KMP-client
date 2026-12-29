package io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.viewmodel

import io.github.esseckers.pursuitofwind.core.refresh.RefreshStatus
import io.github.esseckers.pursuitofwind.core.ui.Freshness
import io.github.esseckers.pursuitofwind.feature.spotdetail.domain.entity.SpotDetailSnapshotEntity
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailInputs
import kotlin.time.Instant

/** When the spot detail screen refreshes the forecast on its own: as it appears, and when the spot moved. */
internal object SpotDetailRefreshPolicy {
    /**
     * True when the cached forecast is missing or older than [Freshness.REFRESH_AFTER], or the last refresh here failed.
     * A forecast stamped later than [now] (the device clock was set back) counts as old. Opening the screen right
     * after Today refreshed fetches nothing. A spot the cache does not have has no forecast stamp: the refresh looks for
     * it among the rider's spots on the server, and fetches a forecast only for a spot that is there.
     */
    fun isDue(
        snapshot: SpotDetailSnapshotEntity,
        refresh: RefreshStatus,
        now: Instant,
    ): Boolean {
        val fetchedAt = snapshot.forecast.updatedAt
        val stale = fetchedAt == null || now < fetchedAt || now - fetchedAt >= Freshness.REFRESH_AFTER
        return stale || refresh.error != null || snapshot.forecast.value.isEmpty()
    }

    /**
     * True while the screen is shown when the spot lies elsewhere than when its forecast was last asked for: the rider
     * moved it, which dropped the forecast of the old place.
     */
    fun hasMoved(
        snapshot: SpotDetailSnapshotEntity,
        inputs: SpotDetailInputs,
    ): Boolean {
        val place = snapshot.spot.value?.location
        val moved = place != null && inputs.place != null && place != inputs.place
        return moved && !inputs.refresh.refreshing && snapshot.forecast.value.isEmpty()
    }
}
