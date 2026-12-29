package io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model

/** One-off events of the map of spots, handled by the app outside the screen. */
internal sealed interface SpotMapEffect {
    /** A new spot was added: on to the answer for it. */
    data object Added : SpotMapEffect

    /** There is nothing left to do here: a spot was changed, or the rider has the spot already. The map closes. */
    data object Finished : SpotMapEffect
}
