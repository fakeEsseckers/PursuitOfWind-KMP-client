package io.github.esseckers.pursuitofwind.feature.spots.presentation.viewmodel

import io.github.esseckers.pursuitofwind.core.location.MyLocationReducer
import io.github.esseckers.pursuitofwind.core.mvi.Reducer
import io.github.esseckers.pursuitofwind.feature.spots.presentation.mapper.SpotsStateMapper
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsInputs
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState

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
                    inputs.copy(cached = result.cached, riderId = result.riderId, catalog = result.catalog)
                }

                SpotsResult.RefreshStarted -> {
                    inputs.copy(refresh = inputs.refresh.started())
                }

                is SpotsResult.RefreshFinished -> {
                    inputs.copy(refresh = inputs.refresh.finished(result.error), catalogError = result.catalogError)
                }

                is SpotsResult.Edited -> {
                    inputs.copy(edits = inputs.edits + (result.spotId to result.edit), saving = inputs.saving + result.spotId)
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

                is SpotsResult.MapChange -> {
                    inputs.mapChange(result)
                }

                is SpotsResult.Location -> {
                    inputs.copy(location = MyLocationReducer.reduce(inputs.location, result.result))
                }
            }
        val computed = SpotsStateMapper.map(next, previous = state)
        return if (computed.content == state.content) computed.copy(content = state.content) else computed
    }

    /** A removed spot is followed again only through "Undo", with the values it had when removed. */
    private fun SpotsInputs.remove(result: SpotsResult.Removal): SpotsInputs =
        when (result) {
            is SpotsResult.RemoveStarted -> copy(edits = edits - result.spotId, removing = removing + result.spotId)
            is SpotsResult.RemoveFinished -> copy(cached = result.cached ?: cached, removing = removing - result.spotId)
            is SpotsResult.RemoveFailed -> copy(removing = removing - result.spotId)
        }

    /** A spot shows as it was from "Undo" on, and the cache shows it from the end of its restore on. */
    private fun SpotsInputs.restore(result: SpotsResult.Restore): SpotsInputs =
        when (result) {
            is SpotsResult.RestoreStarted -> copy(restoring = restoring + (result.spot.id to result.spot))
            is SpotsResult.RestoreFinished -> copy(cached = result.cached ?: cached, restoring = restoring - result.spotId)
            is SpotsResult.RestoreFailed -> copy(restoring = restoring - result.spotId)
        }

    /**
     * A base map that fails before the rider chose a view puts the list on screen by itself; a rider who chose the map
     * keeps it, with its notice. Another attempt clears the failure until it fails again, and only a map that failed is
     * tried again, so a refresh leaves a loaded map where the rider moved it.
     */
    private fun SpotsInputs.mapChange(change: SpotsResult.MapChange): SpotsInputs =
        when (change) {
            is SpotsResult.MapChange.ViewChosen -> {
                copy(view = change.view, viewChosen = true, listFallback = false)
            }

            is SpotsResult.MapChange.BaseMapLoaded -> {
                copy(baseMapFailed = !change.loaded, listFallback = !change.loaded && !viewChosen)
            }

            SpotsResult.MapChange.BaseMapRetried -> {
                if (baseMapFailed) copy(baseMapFailed = false, baseMapAttempt = baseMapAttempt + 1) else this
            }
        }
}
