package io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model

/** One-off events of the map of spots, handled by the app outside the screen. */
internal sealed interface SpotMapEffect {
    /** A spot was added or changed, or the rider setting up turned out to have spots already: the map closes. */
    data object Finished : SpotMapEffect
}
