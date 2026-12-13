package io.github.esseckers.pursuitofwind.feature.spots.presentation.viewmodel

import androidx.lifecycle.viewModelScope
import io.github.esseckers.pursuitofwind.core.launchFinishing
import io.github.esseckers.pursuitofwind.core.location.MyLocation
import io.github.esseckers.pursuitofwind.core.location.MyLocationDriver
import io.github.esseckers.pursuitofwind.core.mvi.MviViewModel
import io.github.esseckers.pursuitofwind.core.ui.SPOT_DRIVE_STEPS
import io.github.esseckers.pursuitofwind.core.ui.message
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.Outcome
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spots.domain.entity.RefreshResultEntity
import io.github.esseckers.pursuitofwind.feature.spots.domain.entity.SpotSettingsEntity
import io.github.esseckers.pursuitofwind.feature.spots.domain.repository.SpotsRepository
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.RemovedSpot
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotEdit
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsEffect
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsInputs
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsIntent
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.transform
import kotlin.time.Duration.Companion.minutes

/**
 * The Spots tab in MVI. While it is shown, the cached spots and the catalog come in as results; the first time it
 * shows, it fetches them. Changes are saved as the rider makes them and show at once:
 *
 * - One save at a time per spot. Taps while it runs only change the edit in the state, and the running save sends the
 *   latest one when it is done, so quick taps cost a request or two, not one each.
 * - The repository runs the writes (saves, removals, undos) one at a time in the order they were made, and finishes
 *   each even when the rider leaves the tab meanwhile. The shared repository runs a refresh and writes from any screen
 *   one at a time, so a refresh never brings back the spots from before a write.
 * - A failed save puts the spot back as cached and says why ([SpotsEffect.SaveFailed]); a removal offers to undo
 *   ([SpotsEffect.Removed]).
 * - The "My location" button on the map, and the camera going to the rider when the tab first shows, follow the rules of
 *   [MyLocation].
 */
internal class SpotsViewModel(
    private val repository: SpotsRepository,
    myLocation: MyLocation,
) : MviViewModel<SpotsState, SpotsIntent, SpotsResult, SpotsEffect>(SpotsState(), SpotsReducer) {
    private val location =
        MyLocationDriver(
            myLocation,
            viewModelScope,
            current = { currentState.inputs.location },
        ) { dispatchResult(SpotsResult.Location(it)) }

    override fun onIntent(intent: SpotsIntent) {
        when (intent) {
            is SpotsIntent.Location -> {
                location.handle(intent.intent)
            }

            SpotsIntent.Refresh -> {
                dispatchResult(SpotsResult.MapChange.BaseMapRetried)
                refresh(asked = true)
            }

            is SpotsIntent.ToggleFavorite -> {
                edit(intent.spotId) { it.copy(favorite = !it.favorite) }
            }

            // From the drive the rider last asked for, so taps faster than the screen still add up.
            is SpotsIntent.ChangeDrive -> {
                edit(
                    intent.spotId,
                ) { it.copy(driveMinutes = SPOT_DRIVE_STEPS.next(it.driveMinutes, intent.step)) }
            }

            is SpotsIntent.Remove -> {
                remove(intent.spotId)
            }

            is SpotsIntent.Undo -> {
                undo(intent.spot)
            }

            is SpotsIntent.OpenSpot -> {
                postEffect(SpotsEffect.OpenSpot(intent.spotId))
            }

            SpotsIntent.AddSpots -> {
                postEffect(SpotsEffect.AddSpots)
            }

            is SpotsIntent.ChangeOnMap -> {
                postEffect(SpotsEffect.ChangeOnMap(intent.spotId))
            }

            is SpotsIntent.Show -> {
                dispatchResult(SpotsResult.MapChange.ViewChosen(intent.view))
            }

            is SpotsIntent.BaseMap -> {
                dispatchResult(SpotsResult.MapChange.BaseMapLoaded(intent.loaded))
            }

            SpotsIntent.RetryBaseMap -> {
                dispatchResult(SpotsResult.MapChange.BaseMapRetried)
            }
        }
    }

    override fun bind(): Flow<SpotsResult> =
        merge(
            repository.snapshot
                .map<_, SpotsResult> { SpotsResult.DataChanged(it.spots, it.riderId, it.catalog.value) }
                .onStart { if (!currentState.inputs.refresh.finished) refresh(asked = false) },
            // The one-time question comes up when the map does (also when the rider switches to it, or it recovers), not over a list.
            select { it.showsMap }.filter { it }.transform<Boolean, SpotsResult> { location.opened() },
        )

    /**
     * One refresh at a time; a second pull while one runs does nothing. The catalog is fetched again only when the rider
     * [asked] for the refresh or it is old.
     */
    private fun refresh(asked: Boolean) {
        if (currentState.inputs.refresh.refreshing) return
        dispatchResult(SpotsResult.RefreshStarted)
        viewModelScope.launchFinishing(
            unfinished = RefreshResultEntity(spots = AppError.Unknown("Refresh did not finish"), catalog = null),
            work = { repository.refresh(asked) },
        ) { ended -> dispatchResult(SpotsResult.RefreshFinished(ended.spots, ended.catalog)) }
    }

    private fun edit(
        spotId: SpotId,
        change: (SpotEdit) -> SpotEdit,
    ) {
        val inputs = currentState.inputs
        if (spotId in inputs.removing) return
        val edit = change(editOf(inputs, spotId) ?: return)
        dispatchResult(SpotsResult.Edited(spotId, edit))
        if (spotId !in inputs.saving) save(spotId)
    }

    /**
     * Saves the rider's edit of [spotId] until its last value is saved, or one fails. The edit is read from the state
     * after each request: a removal drops it, which stops the save.
     */
    private fun save(spotId: SpotId) {
        viewModelScope.launchFinishing(
            unfinished = Outcome.Failure(AppError.Unknown("Saving did not finish")),
            work = {
                repository.save(spotId) {
                    currentState.inputs.edits[spotId]?.let { SpotSettingsEntity(it.driveMinutes.minutes, it.favorite) }
                }
            },
        ) { outcome ->
            when (outcome) {
                is Outcome.Success -> {
                    dispatchResult(SpotsResult.SaveFinished(spotId, outcome.value))
                }

                is Outcome.Failure -> {
                    dispatchResult(SpotsResult.SaveFailed(spotId))
                    postEffect(SpotsEffect.SaveFailed(outcome.error.message()))
                }
            }
        }
    }

    private fun remove(spotId: SpotId) {
        val inputs = currentState.inputs
        if (spotId in inputs.removing) return
        val edit = editOf(inputs, spotId) ?: return
        val listed =
            inputs.cached
                ?.value
                ?.firstOrNull { it.spot.id == spotId }
                ?.spot
        val removed = RemovedSpot(spotId, listed?.name.orEmpty(), edit.driveMinutes.minutes, edit.favorite)
        // Drops the unsent edit, so a save still running stops after its current request instead of following it again.
        dispatchResult(SpotsResult.RemoveStarted(spotId))
        viewModelScope.launchFinishing(
            unfinished = Outcome.Failure(AppError.Unknown("Removing did not finish")),
            work = { repository.remove(spotId) },
        ) { outcome ->
            when (outcome) {
                is Outcome.Success -> {
                    dispatchResult(SpotsResult.RemoveFinished(spotId, outcome.value))
                    postEffect(SpotsEffect.Removed(removed))
                }

                is Outcome.Failure -> {
                    dispatchResult(SpotsResult.RemoveFailed(spotId))
                    postEffect(SpotsEffect.SaveFailed(outcome.error.message()))
                }
            }
        }
    }

    /** Follows [spot] again as it was. It shows again at once, marked as coming back, until that is saved. */
    private fun undo(spot: RemovedSpot) {
        if (spot.id in currentState.inputs.restoring) return
        dispatchResult(SpotsResult.RestoreStarted(spot))
        viewModelScope.launchFinishing(
            unfinished = Outcome.Failure(AppError.Unknown("Restoring did not finish")),
            work = { repository.restore(spot.id, SpotSettingsEntity(spot.drive, spot.favorite)) },
        ) { outcome ->
            when (outcome) {
                is Outcome.Success -> {
                    dispatchResult(SpotsResult.RestoreFinished(spot.id, outcome.value))
                }

                is Outcome.Failure -> {
                    dispatchResult(SpotsResult.RestoreFailed(spot.id))
                    postEffect(SpotsEffect.SaveFailed(outcome.error.message()))
                }
            }
        }
    }

    /** The values [spotId] has now: the rider's unsaved edit, or as cached; null for a spot that is not followed. */
    private fun editOf(
        inputs: SpotsInputs,
        spotId: SpotId,
    ): SpotEdit? =
        inputs.edits[spotId] ?: inputs.cached
            ?.value
            ?.firstOrNull { it.spot.id == spotId }
            ?.let(SpotEdit::of)
}
