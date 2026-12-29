package io.github.esseckers.pursuitofwind.feature.today.domain.entity

import io.github.esseckers.pursuitofwind.data.model.AppError

/** How a refresh went: [error] is why the profile, the spots or a forecast could not be updated, null when all were. */
internal data class RefreshResultEntity(
    val error: AppError? = null,
)
