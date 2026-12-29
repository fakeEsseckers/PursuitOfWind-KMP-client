package io.github.esseckers.pursuitofwind.feature.spots.presentation.model

import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.engine.model.SpotId

/** What the rider can ask of the Spots tab. */
internal sealed interface SpotsIntent {
    /** Pull to refresh, or retry after an error. */
    data object Refresh : SpotsIntent

    /** Send [spotId], its name and where it is, to a friend. */
    data class Share(
        val spotId: SpotId,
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

    /** Change [spotId]: its name, the drive, its place or its water. */
    data class Change(
        val spotId: SpotId,
    ) : SpotsIntent
}
