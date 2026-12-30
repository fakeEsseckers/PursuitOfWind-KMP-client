package id.esseckers.pursuitofwind.feature.alerts.domain.entity

import id.esseckers.pursuitofwind.data.model.AppError
import id.esseckers.pursuitofwind.data.model.Profile
import id.esseckers.pursuitofwind.engine.model.SpotForecast

/**
 * What a check decides on: the rider's profile and the spots whose forecasts were fetched just now. A spot
 * whose forecast could not be fetched is not among [forecasts]; why is in [failures], one entry per such spot.
 */
internal data class AlertsSnapshotEntity(
    val profile: Profile,
    val forecasts: List<SpotForecast>,
    val failures: List<AppError> = emptyList(),
)
