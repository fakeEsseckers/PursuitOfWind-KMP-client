package io.github.esseckers.pursuitofwind.feature.today.domain.entity

import io.github.esseckers.pursuitofwind.data.model.Cached
import io.github.esseckers.pursuitofwind.data.model.Profile
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.engine.model.ForecastHour
import io.github.esseckers.pursuitofwind.engine.model.SpotId

/**
 * Everything Today decides on, as cached right now: the profile, the spots in the daily forecast and their hours.
 * [allLeftOut] is true when the rider has spots and took every one of them out of the forecast.
 */
internal data class TodaySnapshotEntity(
    val profile: Cached<Profile?>,
    val spots: Cached<List<Spot>>,
    val forecasts: Map<SpotId, Cached<List<ForecastHour>>>,
    val allLeftOut: Boolean = false,
)
