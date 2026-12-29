package io.github.esseckers.pursuitofwind.data.model

import io.github.esseckers.pursuitofwind.engine.model.SpotId

/**
 * The rider's [spots], and the ones among them they [leftOut] of the daily forecast. A spot nobody
 * chose about is in the forecast.
 */
public data class ForecastChoice(
    val spots: Cached<List<Spot>>,
    val leftOut: Set<SpotId>,
) {
    /** The spots the rider wants an answer for every day. */
    val inForecast: Cached<List<Spot>> = Cached(spots.value.filter { it.id !in leftOut }, spots.updatedAt)

    /** The rider has spots and wants an answer for none of them. */
    val noneInForecast: Boolean get() = spots.value.isNotEmpty() && inForecast.value.isEmpty()
}
