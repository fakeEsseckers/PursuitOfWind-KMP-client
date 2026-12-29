package io.github.esseckers.pursuitofwind.feature.spotmap.presentation.viewmodel

import io.github.esseckers.pursuitofwind.core.location.MyLocationReducer
import io.github.esseckers.pursuitofwind.core.mvi.Reducer
import io.github.esseckers.pursuitofwind.core.ui.assumedSpotDrive
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.mapper.SpotMapStateMapper
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.PlaceEntry
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapInputs
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapState
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotStep

/**
 * Records each result in the state's inputs and computes the map from them.
 *
 * The form of a spot has its own rules ([SpotFormReducer]). An equal map keeps its instance, so typing a name does not draw the map again.
 */
internal object SpotMapReducer : Reducer<SpotMapState, SpotMapResult> {
    override fun reduce(
        state: SpotMapState,
        result: SpotMapResult,
    ): SpotMapState {
        val inputs = state.inputs
        val next =
            when (result) {
                is SpotMapResult.DataChanged -> inputs.withSnapshot(result)
                SpotMapResult.RefreshStarted -> inputs.copy(refresh = inputs.refresh.started())
                is SpotMapResult.RefreshFinished -> inputs.copy(refresh = inputs.refresh.finished(result.error))
                is SpotMapResult.Form -> SpotFormReducer.reduce(inputs, result)
                is SpotMapResult.Choosing -> if (inputs.browsing) choose(inputs, result) else inputs
                is SpotMapResult.BaseMap -> baseMap(inputs, result)
                is SpotMapResult.Location -> inputs.copy(location = MyLocationReducer.reduce(inputs.location, result.result))
            }
        val computed = SpotMapStateMapper.map(next)
        return if (computed.map == state.map) computed.copy(map = state.map) else computed
    }

    /**
     * New data. The spot to change becomes the draft once it is known. The default drive of a new spot is capped at the
     * longest drive of the profile when that first shows up, which can be later than the first data (a profile not
     * fetched yet); a drive the rider set stays, and so does a later change of the profile.
     */
    private fun SpotMapInputs.withSnapshot(result: SpotMapResult.DataChanged): SpotMapInputs {
        val longest = result.snapshot.maxDrive.takeIf { snapshot?.maxDrive == null && !driveChosen }
        val next =
            copy(
                snapshot = result.snapshot,
                driveMinutes = longest?.let { assumedSpotDrive(it).inWholeMinutes.toInt() } ?: driveMinutes,
            )
        val edited = next.spot(editing)
        return if (draft == null && edited != null) next.copy(draft = SpotMapStateMapper.draftOf(edited, version = 1)) else next
    }

    private fun choose(
        inputs: SpotMapInputs,
        result: SpotMapResult.Choosing,
    ): SpotMapInputs =
        when (result) {
            is SpotMapResult.Choosing.Selected -> {
                inputs.selecting(result.spotId)
            }

            SpotMapResult.Choosing.EditStarted -> {
                inputs.spot(inputs.selected)?.let {
                    inputs.copy(
                        editing = it.id,
                        step = SpotStep.NAME,
                        draft = SpotMapStateMapper.draftOf(it, version = 1),
                        beforeMove = null,
                        // What was typed for the spot changed before says nothing about this one.
                        entry = PlaceEntry(version = inputs.entry.version + 1),
                        selected = null,
                        saveError = null,
                        editedDrive = null,
                    )
                } ?: inputs
            }
        }

    /** Another attempt clears the failure until it fails again, so the message does not stay over a map that loads. */
    private fun baseMap(
        inputs: SpotMapInputs,
        result: SpotMapResult.BaseMap,
    ): SpotMapInputs =
        when (result) {
            is SpotMapResult.BaseMap.Loaded -> inputs.copy(baseMapFailed = !result.loaded)
            SpotMapResult.BaseMap.Retried -> inputs.copy(baseMapFailed = false, baseMapAttempt = inputs.baseMapAttempt + 1)
        }
}
