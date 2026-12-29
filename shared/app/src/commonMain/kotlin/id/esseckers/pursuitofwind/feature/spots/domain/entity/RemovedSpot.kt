package id.esseckers.pursuitofwind.feature.spots.domain.entity

import id.esseckers.pursuitofwind.data.model.Spot

/** A [spot] as it was when the rider removed it, and whether it was [inForecast]: what "Undo" brings back. */
internal data class RemovedSpot(
    val spot: Spot,
    val inForecast: Boolean,
)
