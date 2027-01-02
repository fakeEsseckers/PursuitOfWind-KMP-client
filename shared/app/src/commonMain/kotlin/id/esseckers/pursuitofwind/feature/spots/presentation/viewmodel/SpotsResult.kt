package id.esseckers.pursuitofwind.feature.spots.presentation.viewmodel

import id.esseckers.pursuitofwind.core.map.MapWindUi
import id.esseckers.pursuitofwind.data.model.AppError
import id.esseckers.pursuitofwind.data.model.Cached
import id.esseckers.pursuitofwind.data.model.ForecastChoice
import id.esseckers.pursuitofwind.data.model.Spot
import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.feature.spots.domain.entity.RemovedSpot
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsTab

/** What happened, as the reducer sees it. */
internal sealed interface SpotsResult {
    data class DataChanged(
        val choice: ForecastChoice,
    ) : SpotsResult

    /** The wind at the spots now, for those that have a forecast of this hour. */
    data class WindChanged(
        val winds: Map<SpotId, MapWindUi>,
    ) : SpotsResult

    /** The rider came to the tab; the spots follow. */
    data object Arrived : SpotsResult

    /** The rider turned to [tab]. */
    data class TabShown(
        val tab: SpotsTab,
    ) : SpotsResult

    /** The rider asked to delete [spotId] and is asked whether they mean it; null when they do not. */
    data class RemovalAsked(
        val spotId: SpotId?,
    ) : SpotsResult

    /** How the fetch of the list goes. */
    sealed interface Refresh : SpotsResult

    /** A refresh started, or the rider pulled ([byRider]) while one runs. */
    data class RefreshStarted(
        val byRider: Boolean,
    ) : Refresh

    /** The refresh ended; [error] is null when it worked. */
    data class RefreshFinished(
        val error: AppError?,
    ) : Refresh

    /** The rider set the drive to [spotId]; it shows at once, and a save of [spotId] runs until [SaveFinished]. */
    data class Edited(
        val spotId: SpotId,
        val driveMinutes: Int,
    ) : SpotsResult

    /** The save of [spotId] sent the rider's last change; [cached] was read after it, so it shows the change. */
    data class SaveFinished(
        val spotId: SpotId,
        val cached: Cached<List<Spot>>?,
    ) : SpotsResult

    /** Saving [spotId] failed; the spot shows as cached again. */
    data class SaveFailed(
        val spotId: SpotId,
    ) : SpotsResult

    /** A spot being removed. */
    sealed interface Removal : SpotsResult

    /** [spotId] is hidden while it is being removed. */
    data class RemoveStarted(
        val spotId: SpotId,
    ) : Removal

    /** [spotId] is gone; [cached] was read after that. */
    data class RemoveFinished(
        val spotId: SpotId,
        val cached: Cached<List<Spot>>?,
    ) : Removal

    /** Removing [spotId] failed; it shows again. */
    data class RemoveFailed(
        val spotId: SpotId,
    ) : Removal

    /** A removed spot coming back after "Undo". Its id is the one it had: the spot added in its place has another. */
    sealed interface Restore : SpotsResult

    /** The [removed] spot shows again at once, as it was, while it is added again. */
    data class RestoreStarted(
        val removed: RemovedSpot,
    ) : Restore

    /** The spot that was [spotId] is added again; [cached] was read after that. */
    data class RestoreFinished(
        val spotId: SpotId,
        val cached: Cached<List<Spot>>?,
    ) : Restore

    /** Adding the spot that was [spotId] again failed; it goes away again. */
    data class RestoreFailed(
        val spotId: SpotId,
    ) : Restore
}
