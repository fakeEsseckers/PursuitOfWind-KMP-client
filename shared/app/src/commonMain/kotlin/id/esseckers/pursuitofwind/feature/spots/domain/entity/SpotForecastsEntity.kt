package id.esseckers.pursuitofwind.feature.spots.domain.entity

import id.esseckers.pursuitofwind.data.model.Cached
import id.esseckers.pursuitofwind.data.model.Profile
import id.esseckers.pursuitofwind.engine.model.SpotForecast

/**
 * The cached forecast of each of the rider's [spots] with the moment it was fetched, without hours where there is none,
 * and the [profile] to read it for.
 */
internal data class SpotForecastsEntity(
    val profile: Profile?,
    val spots: List<Cached<SpotForecast>>,
)
