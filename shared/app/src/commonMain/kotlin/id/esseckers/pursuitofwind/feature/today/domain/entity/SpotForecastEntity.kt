package id.esseckers.pursuitofwind.feature.today.domain.entity

import id.esseckers.pursuitofwind.data.model.Spot
import id.esseckers.pursuitofwind.engine.model.ForecastHour

/** A spot with its cached forecast hours. */
internal data class SpotForecastEntity(
    val spot: Spot,
    val hours: List<ForecastHour>,
)
