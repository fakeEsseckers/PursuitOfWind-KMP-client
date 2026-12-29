package io.github.esseckers.pursuitofwind.feature.spots.presentation.model

import io.github.esseckers.pursuitofwind.core.ui.Step
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.engine.model.SpotId

/** What the rider can ask of the Spots tab. */
internal sealed interface SpotsIntent {
    /** Pull to refresh, or retry after an error. */
    data object Refresh : SpotsIntent

    /** Moves the drive to [spotId] one [step] longer or shorter; saved at once. */
    data class ChangeDrive(
        val spotId: SpotId,
        val step: Step,
    ) : SpotsIntent

    /** Deletes [spotId]; it can be brought back with [Undo]. */
    data class Remove(
        val spotId: SpotId,
    ) : SpotsIntent

    /** Adds the removed [spot] again as it was. */
    data class Undo(
        val spot: Spot,
    ) : SpotsIntent

    /** Show the hourly forecast of [spotId]. */
    data class OpenSpot(
        val spotId: SpotId,
    ) : SpotsIntent

    /** Add a spot on the map. */
    data object AddSpot : SpotsIntent

    /** Rename, move or turn [spotId] on the map. */
    data class ChangeOnMap(
        val spotId: SpotId,
    ) : SpotsIntent
}
