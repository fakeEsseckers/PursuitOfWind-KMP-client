package io.github.esseckers.pursuitofwind.data.fake

/**
 * What the fake server makes its answers from. Everything it generates (tokens, weather, flaky failures) comes from
 * [randomSeed], so the same seed, clock and requests always give the same responses. It starts empty, like a live
 * server for a new rider: no profile and no spots.
 *
 * [weather] is the weather at every spot; without it each spot has its own, worked out from its place.
 */
public data class Seed(
    val randomSeed: Long = 1,
    val weather: ForecastProfile? = null,
)

/** How much a new model run moves the wind three days out, like a real forecast update: a few knots, a few degrees. */
internal const val LIVE_DRIFT_KN: Double = 4.0
internal const val LIVE_DRIFT_DEG: Double = 15.0
