package io.github.esseckers.pursuitofwind.feature.spotpicker.data.repository

import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.errorOrNull
import io.github.esseckers.pursuitofwind.data.repository.ProfileRepository
import io.github.esseckers.pursuitofwind.data.repository.SpotRepository
import io.github.esseckers.pursuitofwind.feature.spotpicker.domain.entity.SpotChangeEntity
import io.github.esseckers.pursuitofwind.feature.spotpicker.domain.entity.SpotPickerSnapshotEntity
import io.github.esseckers.pursuitofwind.feature.spotpicker.domain.repository.SpotPickerRepository
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** [SpotPickerRepository] over the shared [SpotRepository], which stays the single source of truth. */
internal class SpotPickerRepositoryImpl(
    private val spots: SpotRepository,
    profiles: ProfileRepository,
) : SpotPickerRepository {
    // One snapshot with the profile in it: nothing is shown before the longest drive is known, or known to be missing.
    override val snapshot: Flow<SpotPickerSnapshotEntity> =
        combine(spots.catalog, spots.mySpots, profiles.profile) { catalog, mine, profile ->
            SpotPickerSnapshotEntity(catalog, mine.value, profile.value?.rider?.maxDrive)
        }

    override suspend fun refresh(asked: Boolean): AppError? =
        coroutineScope {
            val catalog = async { if (asked) spots.refreshCatalog() else spots.refreshCatalogIfStale() }
            val mine = spots.refreshMySpots()
            catalog.await().errorOrNull() ?: mine.errorOrNull()
        }

    override suspend fun save(changes: List<SpotChangeEntity>): AppError? {
        for (change in changes) {
            spots.follow(change.spotId, change.drive, change.favorite).errorOrNull()?.let { return it }
        }
        return null
    }
}
