package id.esseckers.pursuitofwind.feature.spots.presentation.model

import id.esseckers.pursuitofwind.core.ui.Step
import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.feature.spots.domain.entity.RemovedSpot

/** What the rider can ask of the Spots tab. */
internal sealed interface SpotsIntent {
    /** Takes the rider away from the tab and changes nothing on it: another screen opens, or a site. */
    sealed interface Leave : SpotsIntent

    /** Pull to refresh, or retry after an error. */
    data object Refresh : SpotsIntent

    /** Turn to the spots in the forecast, or to all of them. */
    data class ShowTab(
        val tab: SpotsTab,
    ) : SpotsIntent

    /** One step less or more of the drive to [spotId]; saved at once. */
    data class ChangeDrive(
        val spotId: SpotId,
        val step: Step,
    ) : SpotsIntent

    /** Takes [spotId] into the daily forecast or out of it; saved at once. */
    data class SetInForecast(
        val spotId: SpotId,
        val inForecast: Boolean,
    ) : SpotsIntent

    /** Show the way to [spotId] in a maps app. */
    data class Route(
        val spotId: SpotId,
    ) : SpotsIntent

    /** Send [spotId], its name and where it is, to a friend. */
    data class Share(
        val spotId: SpotId,
    ) : SpotsIntent

    /** Asks the rider whether they mean to delete [spotId]. */
    data class AskToRemove(
        val spotId: SpotId,
    ) : SpotsIntent

    /** The rider keeps the spot they were asked about. */
    data object KeepSpot : SpotsIntent

    /** Deletes [spotId]; it can be brought back with [Undo]. */
    data class Remove(
        val spotId: SpotId,
    ) : SpotsIntent

    /** Adds the [removed] spot again as it was. */
    data class Undo(
        val removed: RemovedSpot,
    ) : SpotsIntent

    /** Show the hourly forecast of [spotId]. */
    data class OpenSpot(
        val spotId: SpotId,
    ) : Leave

    /** Add a spot on the map. */
    data object AddSpot : Leave

    /** Show where the small maps come from. */
    data object OpenMapSource : Leave

    /** Change [spotId]: its name, the drive, its place or its water. */
    data class Change(
        val spotId: SpotId,
    ) : Leave
}
