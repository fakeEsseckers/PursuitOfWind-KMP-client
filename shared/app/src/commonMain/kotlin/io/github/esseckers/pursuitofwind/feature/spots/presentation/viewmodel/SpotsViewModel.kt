package io.github.esseckers.pursuitofwind.feature.spots.presentation.viewmodel

import androidx.lifecycle.viewModelScope
import io.github.esseckers.pursuitofwind.core.launchFinishing
import io.github.esseckers.pursuitofwind.core.mvi.MviViewModel
import io.github.esseckers.pursuitofwind.core.ui.message
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.Outcome
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spots.domain.repository.SpotsRepository
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsEffect
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsIntent
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart

/**
 * The Spots tab in MVI. While it is shown, the cached spots come in as results; the first time it shows, it fetches
 * them. A spot is changed on the map; here it is taken out and put back:
 *
 * - The repository runs the writes (removals, undos) one at a time in the order they were made, and finishes each even
 *   when the rider leaves the tab meanwhile. The shared repository runs a refresh and writes from any screen one at a
 *   time, so a refresh never brings back the spots from before a write.
 * - A removal shows at once and offers to undo ([SpotsEffect.Removed]), which adds the spot again. One that fails is
 *   taken back on screen and says why ([SpotsEffect.SaveFailed]).
 */
internal class SpotsViewModel(
    private val repository: SpotsRepository,
) : MviViewModel<SpotsState, SpotsIntent, SpotsResult, SpotsEffect>(SpotsState(), SpotsReducer) {
    override fun onIntent(intent: SpotsIntent) {
        when (intent) {
            SpotsIntent.Refresh -> refresh()
            is SpotsIntent.Share -> share(intent.spotId)
            is SpotsIntent.Remove -> remove(intent.spotId)
            is SpotsIntent.Undo -> undo(intent.spot)
            is SpotsIntent.OpenSpot -> postEffect(SpotsEffect.OpenSpot(intent.spotId))
            SpotsIntent.AddSpot -> postEffect(SpotsEffect.AddSpot)
            is SpotsIntent.Change -> postEffect(SpotsEffect.Change(intent.spotId))
        }
    }

    override fun bind(): Flow<SpotsResult> =
        repository.spots
            .map<_, SpotsResult> { SpotsResult.DataChanged(it) }
            .onStart { if (!currentState.inputs.refresh.finished) refresh() }

    /** One refresh at a time; a second pull while one runs does nothing. */
    private fun refresh() {
        if (currentState.inputs.refresh.refreshing) return
        dispatchResult(SpotsResult.RefreshStarted)
        viewModelScope.launchFinishing(
            unfinished = AppError.Unknown("Refresh did not finish"),
            work = { repository.refresh() },
        ) { error -> dispatchResult(SpotsResult.RefreshFinished(error)) }
    }

    private fun share(spotId: SpotId) {
        currentState.inputs.spot(spotId)?.let { postEffect(SpotsEffect.Share(it)) }
    }

    private fun remove(spotId: SpotId) {
        val inputs = currentState.inputs
        val spot = inputs.spot(spotId)
        if (spotId in inputs.removing || spot == null) return
        dispatchResult(SpotsResult.RemoveStarted(spotId))
        viewModelScope.launchFinishing(
            unfinished = Outcome.Failure(AppError.Unknown("Removing did not finish")),
            work = { repository.remove(spotId) },
        ) { outcome ->
            when (outcome) {
                is Outcome.Success -> {
                    dispatchResult(SpotsResult.RemoveFinished(spotId, outcome.value))
                    postEffect(SpotsEffect.Removed(spot))
                }

                is Outcome.Failure -> {
                    dispatchResult(SpotsResult.RemoveFailed(spotId))
                    postEffect(SpotsEffect.SaveFailed(outcome.error.message()))
                }
            }
        }
    }

    /** Adds [spot] again as it was. It shows again at once, marked as coming back, until that is saved. */
    private fun undo(spot: Spot) {
        if (spot.id in currentState.inputs.restoring) return
        dispatchResult(SpotsResult.RestoreStarted(spot))
        viewModelScope.launchFinishing(
            unfinished = Outcome.Failure(AppError.Unknown("Restoring did not finish")),
            work = { repository.restore(spot) },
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
}
