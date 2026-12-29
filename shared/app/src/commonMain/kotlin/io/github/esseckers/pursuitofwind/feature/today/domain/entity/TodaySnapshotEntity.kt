package io.github.esseckers.pursuitofwind.feature.today.domain.entity

import io.github.esseckers.pursuitofwind.data.model.Cached
import io.github.esseckers.pursuitofwind.data.model.Profile
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.engine.model.ForecastHour
import io.github.esseckers.pursuitofwind.engine.model.SpotId

/** Everything Today decides on, as cached right now: profile, spots and their forecasts. */
internal data class TodaySnapshotEntity(
    val profile: Cached<Profile?>,
    val spots: Cached<List<Spot>>,
    val forecasts: Map<SpotId, Cached<List<ForecastHour>>>,
)
