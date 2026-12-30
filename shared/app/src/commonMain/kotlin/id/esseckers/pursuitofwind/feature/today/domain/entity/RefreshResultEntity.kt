package id.esseckers.pursuitofwind.feature.today.domain.entity

import id.esseckers.pursuitofwind.data.model.AppError

/** How a refresh went: [error] is why the profile, the spots or a forecast could not be updated, null when all were. */
internal data class RefreshResultEntity(
    val error: AppError? = null,
)
