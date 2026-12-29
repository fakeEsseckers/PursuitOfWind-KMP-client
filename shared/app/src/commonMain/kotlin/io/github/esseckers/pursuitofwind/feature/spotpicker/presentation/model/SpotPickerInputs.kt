package io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.model

import io.github.esseckers.pursuitofwind.core.location.MyLocationState
import io.github.esseckers.pursuitofwind.core.map.CatalogView
import io.github.esseckers.pursuitofwind.core.refresh.RefreshStatus
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spotpicker.domain.entity.SpotPickerSnapshotEntity

/**
 * What [SpotPickerState] is computed from: the cached [snapshot] (null until it arrives), how the refresh and the save
 * are going, and the rider's [choices], which overlay the followed spots until they are saved; then the [view], the
 * spot picked on the map ([mapSpot]) and how the map's base map is doing ([baseMapFailed], [baseMapAttempt]); the
 * rider's own [location] on the map. [settingUp] is set once, when the picker opens: it is the last step of onboarding,
 * which the rider goes on from, and not a visit from a tab to change the choice. [knownAtOpening] are the spots this
 * phone knew in the first snapshot the picker got, the catalog and the followed ones; null until then.
 */
internal data class SpotPickerInputs(
    val snapshot: SpotPickerSnapshotEntity? = null,
    val refresh: RefreshStatus = RefreshStatus(),
    val choices: Map<SpotId, SpotChoice> = emptyMap(),
    val saving: Boolean = false,
    val saveError: AppError? = null,
    val view: CatalogView = CatalogView.MAP,
    val mapSpot: SpotId? = null,
    val baseMapFailed: Boolean = false,
    val baseMapAttempt: Int = 0,
    val location: MyLocationState = MyLocationState(),
    val settingUp: Boolean = false,
    val knownAtOpening: Set<SpotId>? = null,
) {
    /**
     * Whether the rider added a spot on the map in this visit: it is followed and saved already, and still something
     * they did here. Told from a favorite that this phone did not know at all when the picker opened, which is what a
     * spot made here is. A favorite of a spot the phone knew is not it, wherever it comes from: a change made on another
     * screen that lands late, or one the server has and the cache had missed.
     */
    val spotAdded: Boolean
        get() {
            val known = knownAtOpening
            return known != null && snapshot != null && snapshot.mySpots.any { it.favorite && it.spot.id !in known }
        }
}

/** The rider's choice for one spot: a favorite or not, and the drive from home in minutes. */
internal data class SpotChoice(
    val selected: Boolean,
    val driveMinutes: Int,
)
