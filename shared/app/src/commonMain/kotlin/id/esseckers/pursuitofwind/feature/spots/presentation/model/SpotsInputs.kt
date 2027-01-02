package id.esseckers.pursuitofwind.feature.spots.presentation.model

import id.esseckers.pursuitofwind.core.map.MapWindUi
import id.esseckers.pursuitofwind.core.refresh.RefreshStatus
import id.esseckers.pursuitofwind.data.model.Cached
import id.esseckers.pursuitofwind.data.model.Spot
import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.feature.spots.domain.entity.RemovedSpot

/**
 * What [SpotsState] is computed from: the cached spots (null until they arrive) and the ones among them the rider
 * [leftOut] of the forecast, the [winds] at the spots now, how the refresh is going and whether the rider [pulled] for
 * it, the [tab] shown, the drives the rider set ([edits], in minutes) shown on top of the cache, the spots [saving] with
 * a save running, the spot the rider is asked about before it is removed ([confirming]), the spots [removing] that are
 * hidden meanwhile, and the spots [restoring] after "Undo", shown again at once as they were until the cache has them
 * again. While [arriving] the rider has just come to the tab, and the next spots decide which list they find: all of
 * them when none is in the forecast.
 */
internal data class SpotsInputs(
    val cached: Cached<List<Spot>>? = null,
    val leftOut: Set<SpotId> = emptySet(),
    val winds: Map<SpotId, MapWindUi> = emptyMap(),
    val refresh: RefreshStatus = RefreshStatus(),
    val pulled: Boolean = false,
    val tab: SpotsTab = SpotsTab.IN_FORECAST,
    val edits: Map<SpotId, Int> = emptyMap(),
    val saving: Set<SpotId> = emptySet(),
    val confirming: SpotId? = null,
    val arriving: Boolean = false,
    val removing: Set<SpotId> = emptySet(),
    val restoring: Map<SpotId, RemovedSpot> = emptyMap(),
) {
    /** The spot [id] as cached. */
    fun spot(id: SpotId): Spot? = cached?.value?.firstOrNull { it.id == id }
}
