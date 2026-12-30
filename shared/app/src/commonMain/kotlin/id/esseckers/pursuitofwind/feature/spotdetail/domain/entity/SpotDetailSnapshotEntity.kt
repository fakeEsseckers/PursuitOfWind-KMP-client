package id.esseckers.pursuitofwind.feature.spotdetail.domain.entity

import id.esseckers.pursuitofwind.data.model.Cached
import id.esseckers.pursuitofwind.data.model.Profile
import id.esseckers.pursuitofwind.data.model.Spot
import id.esseckers.pursuitofwind.engine.model.ForecastHour

/**
 * Everything the spot detail screen shows, from the cache: the rider's [profile], the [spot] (null when it is not one of
 * the rider's spots), and its [forecast] hours.
 */
internal data class SpotDetailSnapshotEntity(
    val profile: Cached<Profile?>,
    val spot: Cached<Spot?>,
    val forecast: Cached<List<ForecastHour>>,
)
