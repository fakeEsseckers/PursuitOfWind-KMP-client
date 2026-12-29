package io.github.esseckers.pursuitofwind.feature.spots.presentation.model

import io.github.esseckers.pursuitofwind.core.refresh.RefreshStatus
import io.github.esseckers.pursuitofwind.data.model.Cached
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.engine.model.SpotId

/**
 * What [SpotsState] is computed from: the cached spots (null until they arrive), how the refresh is going, the drives
 * the rider set ([edits], in minutes) shown on top of the cache, the spots [saving] with a save running, the spots
 * [removing] that are hidden while they are being removed, and the spots [restoring] after "Undo", shown again at once
 * as they were until the cache has them again.
 */
internal data class SpotsInputs(
    val cached: Cached<List<Spot>>? = null,
    val refresh: RefreshStatus = RefreshStatus(),
    val edits: Map<SpotId, Int> = emptyMap(),
    val saving: Set<SpotId> = emptySet(),
    val removing: Set<SpotId> = emptySet(),
    val restoring: Map<SpotId, Spot> = emptyMap(),
) {
    /** The spot [id] as cached. */
    fun spot(id: SpotId): Spot? = cached?.value?.firstOrNull { it.id == id }
}
