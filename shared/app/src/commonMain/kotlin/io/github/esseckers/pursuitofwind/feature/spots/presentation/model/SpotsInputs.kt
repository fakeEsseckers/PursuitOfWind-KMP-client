package io.github.esseckers.pursuitofwind.feature.spots.presentation.model

import io.github.esseckers.pursuitofwind.core.location.MyLocationState
import io.github.esseckers.pursuitofwind.core.map.CatalogView
import io.github.esseckers.pursuitofwind.core.refresh.RefreshStatus
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.Cached
import io.github.esseckers.pursuitofwind.data.model.MySpot
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import kotlin.time.Duration

/**
 * What [SpotsState] is computed from: the cached spots (null until they arrive), how the refresh is going, the
 * rider's [edits] shown on top of the cache, the spots [saving] with a save running, the spots [removing] that are
 * hidden while they are being removed, and the spots [restoring] after "Undo", shown again at once as they were until
 * they are followed again. [riderId] tells the spots the rider added.
 *
 * The map: the whole [catalog] and why it could not be fetched ([catalogError]), the [view] the rider is on (the map
 * first), whether they chose it themselves ([viewChosen]), and how the base map is doing ([baseMapFailed],
 * [baseMapAttempt]). A base map that fails before the rider chose a view puts the list on screen ([listFallback]);
 * choosing the map again keeps it, with its notice. The rider's own [location] on the map is the same on every map.
 */
internal data class SpotsInputs(
    val cached: Cached<List<MySpot>>? = null,
    val refresh: RefreshStatus = RefreshStatus(),
    val edits: Map<SpotId, SpotEdit> = emptyMap(),
    val saving: Set<SpotId> = emptySet(),
    val removing: Set<SpotId> = emptySet(),
    val restoring: Map<SpotId, RemovedSpot> = emptyMap(),
    val riderId: String? = null,
    val catalogError: AppError? = null,
    val catalog: List<Spot> = emptyList(),
    val view: CatalogView = CatalogView.MAP,
    val viewChosen: Boolean = false,
    val listFallback: Boolean = false,
    val baseMapFailed: Boolean = false,
    val baseMapAttempt: Int = 0,
    val location: MyLocationState = MyLocationState(),
)

/** A followed spot's drive in minutes and favorite flag, as the rider set them. */
internal data class SpotEdit(
    val driveMinutes: Int,
    val favorite: Boolean,
) {
    companion object {
        /** How [spot] is followed now. */
        fun of(spot: MySpot): SpotEdit = SpotEdit(driveMinutes = spot.drive.inWholeMinutes.toInt(), favorite = spot.favorite)
    }
}

/** A spot just removed, with what it takes to show it and follow it again as it was. */
internal data class RemovedSpot(
    val id: SpotId,
    val name: String,
    val drive: Duration,
    val favorite: Boolean,
)
