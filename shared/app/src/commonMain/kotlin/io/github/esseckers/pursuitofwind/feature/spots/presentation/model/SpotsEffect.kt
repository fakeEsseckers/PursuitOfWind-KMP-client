package io.github.esseckers.pursuitofwind.feature.spots.presentation.model

import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spots.domain.entity.RemovedSpot
import org.jetbrains.compose.resources.StringResource

/** One-off events of the Spots tab, handled by the app outside the screen. */
internal sealed interface SpotsEffect {
    /** Navigate to the forecast of [spotId]. */
    data class OpenSpot(
        val spotId: SpotId,
    ) : SpotsEffect

    /** Navigate to the map to add a spot. */
    data object AddSpot : SpotsEffect

    /** Navigate to the map to change [spotId]. */
    data class Change(
        val spotId: SpotId,
    ) : SpotsEffect

    /** Open the way to [destination] in a maps app. */
    data class OpenRoute(
        val destination: GeoPoint,
    ) : SpotsEffect

    /** Offer the message about [spot] to the apps that take text. */
    data class Share(
        val spot: Spot,
    ) : SpotsEffect

    /** The [removed] spot is deleted; offer to undo. */
    data class Removed(
        val removed: RemovedSpot,
    ) : SpotsEffect

    /** A removal or an undo could not be saved and was taken back on screen; [reason] says why. */
    data class SaveFailed(
        val reason: StringResource,
    ) : SpotsEffect
}
