package io.github.esseckers.pursuitofwind.feature.today.presentation.viewmodel

import io.github.esseckers.pursuitofwind.core.refresh.RefreshStatus
import io.github.esseckers.pursuitofwind.core.ui.Freshness
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.today.domain.entity.TodaySnapshotEntity
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.TodayInputs
import kotlin.time.Instant

/** When Today refreshes on its own: as it appears again, and when a spot is new or moved. */
internal object TodayRefreshPolicy {
    /**
     * True when the screen should refresh as it (re)appears: never refreshed, the last refresh failed, is older than
     * [Freshness.REFRESH_AFTER] or later than [now], or a spot has no cached forecast yet.
     */
    fun isDue(
        snapshot: TodaySnapshotEntity,
        refresh: RefreshStatus,
        now: Instant,
    ): Boolean {
        val startedAt = refresh.startedAt
        return startedAt == null ||
            refresh.error != null ||
            // A device clock set back makes the last refresh look like it is from the future.
            now < startedAt ||
            now - startedAt >= Freshness.REFRESH_AFTER ||
            snapshot.spots.value.any { snapshot.forecasts[it.id]?.value.isNullOrEmpty() }
    }

    /**
     * True while the screen is shown when a spot has no cached forecast and the last refresh was not for it: the rider
     * just added it, or moved it to another place. A spot whose forecast the last refresh failed to fetch waits for a
     * pull or for [isDue], so an offline device does not refresh in a loop.
     */
    fun hasNewSpot(
        snapshot: TodaySnapshotEntity,
        inputs: TodayInputs,
    ): Boolean =
        !inputs.refresh.refreshing &&
            snapshot.spots.value.any {
                inputs.refreshedSpots[it.id] != it.location && snapshot.forecasts[it.id]?.value.isNullOrEmpty()
            }

    /** The spots of [snapshot] and where they lie, which a refresh started now fetches the forecasts of. */
    fun spots(snapshot: TodaySnapshotEntity?): Map<SpotId, GeoPoint> =
        snapshot
            ?.spots
            ?.value
            .orEmpty()
            .associate { it.id to it.location }
}
