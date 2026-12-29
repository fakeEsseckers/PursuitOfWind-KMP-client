package io.github.esseckers.pursuitofwind.feature.today.domain.entity

import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.engine.model.ForecastHour

/** A spot with its cached forecast hours. */
internal data class SpotForecastEntity(
    val spot: Spot,
    val hours: List<ForecastHour>,
)
