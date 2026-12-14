package io.github.esseckers.pursuitofwind.feature.spots.domain.entity

import io.github.esseckers.pursuitofwind.data.model.AppError

/** How a refresh of the Spots tab ended: the error of the rider's [spots] and that of the [catalog], each null when it worked. */
internal data class RefreshResultEntity(
    val spots: AppError?,
    val catalog: AppError?,
)
