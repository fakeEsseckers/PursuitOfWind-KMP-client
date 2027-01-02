package id.esseckers.pursuitofwind.feature.spots.presentation.viewmodel

import id.esseckers.pursuitofwind.core.mvi.Reducer
import id.esseckers.pursuitofwind.data.model.ForecastChoice
import id.esseckers.pursuitofwind.feature.spots.presentation.mapper.SpotsStateMapper
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsInputs
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsTab

/**
 * Records each result in the state's inputs and computes the tab from them. An edit stays on top of the cache until its
 * save ends, and a removed spot stays hidden until its removal ends: whatever the cache emits meanwhile, an earlier
 * value never shows. A write ends with the cache read after it, so the overlay goes even when the tab was not watching
 * the cache. Equal content keeps its instance, so unchanged cards skip recomposition.
 */
internal object SpotsReducer : Reducer<SpotsState, SpotsResult> {
    override fun reduce(
        state: SpotsState,
        result: SpotsResult,
    ): SpotsState {
        val inputs = state.inputs
        val next =
            when (result) {
                is SpotsResult.DataChanged -> {
                    inputs.with(result.choice)
                }

                is SpotsResult.WindChanged -> {
                    inputs.copy(winds = result.winds)
                }

                SpotsResult.Arrived -> {
                    inputs.copy(arriving = true)
                }

                is SpotsResult.TabShown -> {
                    // The rider chose: spots that arrive after it do not choose for them.
                    inputs.copy(tab = result.tab, arriving = false)
                }

                is SpotsResult.RemovalAsked -> {
                    inputs.copy(confirming = result.spotId)
                }

                is SpotsResult.Refresh -> {
                    inputs.refresh(result)
                }

                is SpotsResult.Edited -> {
                    inputs.copy(edits = inputs.edits + (result.spotId to result.driveMinutes), saving = inputs.saving + result.spotId)
                }

                is SpotsResult.SaveFinished -> {
                    inputs.copy(
                        cached = result.cached ?: inputs.cached,
                        edits = inputs.edits - result.spotId,
                        saving = inputs.saving - result.spotId,
                    )
                }

                is SpotsResult.SaveFailed -> {
                    inputs.copy(edits = inputs.edits - result.spotId, saving = inputs.saving - result.spotId)
                }

                is SpotsResult.Removal -> {
                    inputs.remove(result)
                }

                is SpotsResult.Restore -> {
                    inputs.restore(result)
                }
            }
        val computed = SpotsStateMapper.map(next)
        return if (computed.content == state.content) computed.copy(content = state.content) else computed
    }

    /** A pull counts until the refresh ends, also one that joined a refresh the tab started on its own. */
    private fun SpotsInputs.refresh(result: SpotsResult.Refresh): SpotsInputs =
        when (result) {
            is SpotsResult.RefreshStarted -> copy(refresh = refresh.started(), pulled = pulled || result.byRider)
            is SpotsResult.RefreshFinished -> copy(refresh = refresh.finished(result.error), pulled = false)
        }

    /** A removed spot comes back only through "Undo", with the values it had when removed. */
    private fun SpotsInputs.remove(result: SpotsResult.Removal): SpotsInputs =
        when (result) {
            is SpotsResult.RemoveStarted -> copy(edits = edits - result.spotId, removing = removing + result.spotId, confirming = null)
            is SpotsResult.RemoveFinished -> copy(cached = result.cached ?: cached, removing = removing - result.spotId)
            is SpotsResult.RemoveFailed -> copy(removing = removing - result.spotId)
        }

    /** A spot shows as it was from "Undo" on, and the cache shows it from the end of its restore on. */
    private fun SpotsInputs.restore(result: SpotsResult.Restore): SpotsInputs =
        when (result) {
            is SpotsResult.RestoreStarted -> copy(restoring = restoring + (result.removed.spot.id to result.removed))
            is SpotsResult.RestoreFinished -> copy(cached = result.cached ?: cached, restoring = restoring - result.spotId)
            is SpotsResult.RestoreFailed -> copy(restoring = restoring - result.spotId)
        }

    /** An empty list is no place to arrive at: with no spot in the forecast the rider finds all of them. */
    private fun SpotsInputs.with(choice: ForecastChoice): SpotsInputs =
        copy(
            cached = choice.spots,
            leftOut = choice.leftOut,
            tab = if (arriving && choice.noneInForecast) SpotsTab.ALL else tab,
            arriving = arriving && choice.spots.value.isEmpty(),
        )
}
