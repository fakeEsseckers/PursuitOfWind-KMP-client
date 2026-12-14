package io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.viewmodel

import io.github.esseckers.pursuitofwind.core.mvi.Reducer
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.mapper.SpotDetailStateMapper
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailInputs
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailState
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailState.Content

/**
 * Records each result in the state's inputs and computes the screen from them.
 * Parts of the screen that did not change keep their instances: a tap on an hour changes the details, not the chart, so
 * the chart is not drawn again.
 *
 * A selection reuses the engine's answer kept in the state; every other result maps everything again, which also keeps
 * that answer up to date with the data and the time.
 */
internal class SpotDetailReducer : Reducer<SpotDetailState, SpotDetailResult> {
    override fun reduce(
        state: SpotDetailState,
        result: SpotDetailResult,
    ): SpotDetailState {
        val inputs = state.inputs
        val computed =
            when (result) {
                is SpotDetailResult.DataChanged -> {
                    map(inputs.copy(snapshot = result.snapshot))
                }

                is SpotDetailResult.ClockTicked -> {
                    map(inputs.copy(now = result.now))
                }

                is SpotDetailResult.RefreshStarted -> {
                    map(inputs.copy(refresh = inputs.refresh.started(at = result.at)))
                }

                is SpotDetailResult.RefreshFinished -> {
                    map(inputs.copy(refresh = inputs.refresh.finished(result.error)))
                }

                is SpotDetailResult.BaseMapLoaded -> {
                    map(inputs.copy(baseMapFailed = !result.loaded))
                }

                SpotDetailResult.AddStarted -> {
                    map(inputs.copy(adding = true, addError = null))
                }

                is SpotDetailResult.AddFinished -> {
                    map(inputs.copy(adding = false, added = result.error == null, addError = result.error))
                }

                // A tap on an hour: the forecast is the same, so only the hour shown is worked out.
                is SpotDetailResult.Selected -> {
                    SpotDetailStateMapper.select(state, result.selection)
                }
            }
        return computed.copy(content = keepUnchanged(state.content, computed.content))
    }

    /** Once the cache shows the spot as followed, "added" has done its job: unfollowing it later offers the button again. */
    private fun map(inputs: SpotDetailInputs): SpotDetailState {
        val caughtUp = inputs.added && inputs.snapshot?.spot?.value != null
        return SpotDetailStateMapper.map(if (caughtUp) inputs.copy(added = false) else inputs)
    }

    private fun keepUnchanged(
        previous: Content,
        next: Content,
    ): Content =
        when (previous) {
            next -> {
                previous
            }

            is Content.Ready if next is Content.Ready -> {
                Content.Ready(
                    day = next.day,
                    map = if (next.map == previous.map) previous.map else next.map,
                    chart = if (next.chart == previous.chart) previous.chart else next.chart,
                    selected = if (next.selected == previous.selected) previous.selected else next.selected,
                    nowOffset = next.nowOffset,
                )
            }

            else -> {
                next
            }
        }
}
