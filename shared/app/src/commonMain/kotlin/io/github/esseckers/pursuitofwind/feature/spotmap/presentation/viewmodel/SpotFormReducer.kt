package io.github.esseckers.pursuitofwind.feature.spotmap.presentation.viewmodel

import io.github.esseckers.pursuitofwind.core.ui.SPOT_DRIVE_STEPS
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.mapper.SpotMapPanelMapper
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.PlaceSource
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapInputs
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotStep

/**
 * The form of a spot, step by step.
 *
 * - A new spot goes through [SpotStep]s in order, and back again without losing what was said. A spot being changed
 *   starts at the last one and goes through the others only when the rider moves it.
 * - Each step hears only its own answers: a tap on the map says where the water is only while that is asked.
 * - While a save runs, the spot stays as it was sent. The name and the drive still change, as the fields show them, and
 *   a retry after a failure sends them.
 */
internal object SpotFormReducer {
    fun reduce(
        inputs: SpotMapInputs,
        result: SpotMapResult.Form,
    ): SpotMapInputs =
        when (result) {
            is SpotMapResult.Placing -> {
                if (inputs.step == SpotStep.PLACE &&
                    !inputs.browsing
                ) {
                    SpotPlaceReducer.place(inputs, result)
                } else {
                    inputs
                }
            }

            is SpotMapResult.Shoring -> {
                if (inputs.step == SpotStep.WATER) SpotPlaceReducer.shore(inputs, result) else inputs
            }

            is SpotMapResult.Describing -> {
                describe(inputs, result)
            }

            is SpotMapResult.Stepping -> {
                if (inputs.saving || inputs.browsing) inputs else step(inputs, result)
            }

            is SpotMapResult.Saving -> {
                save(inputs, result)
            }
        }

    private fun describe(
        inputs: SpotMapInputs,
        result: SpotMapResult.Describing,
    ): SpotMapInputs =
        when (result) {
            is SpotMapResult.Describing.Renamed -> {
                inputs.copy(draft = inputs.draft?.copy(name = result.name))
            }

            // From the drive the form shows: for a spot being changed that is the stored one until this first step.
            is SpotMapResult.Describing.DriveChanged -> {
                val drive = SPOT_DRIVE_STEPS.next(inputs.formDrive, result.step)
                if (inputs.editing != null) inputs.copy(editedDrive = drive) else inputs.copy(driveMinutes = drive, driveChosen = true)
            }
        }

    private fun step(
        inputs: SpotMapInputs,
        result: SpotMapResult.Stepping,
    ): SpotMapInputs =
        when (result) {
            SpotMapResult.Stepping.Forward -> {
                forward(inputs)
            }

            SpotMapResult.Stepping.Back -> {
                back(inputs)
            }

            SpotMapResult.Stepping.MoveStarted -> {
                if (inputs.step == SpotStep.NAME && inputs.editing != null) {
                    inputs.copy(step = SpotStep.PLACE, source = PlaceSource.MAP, beforeMove = inputs.beforeMove ?: inputs.draft)
                } else {
                    inputs
                }
            }
        }

    /** The next step, once this one has its answer. The place on the map has a button of its own, which says where. */
    private fun forward(inputs: SpotMapInputs): SpotMapInputs {
        val found = inputs.entry.found.takeIf { inputs.step == SpotStep.PLACE && inputs.source == PlaceSource.COORDINATES }
        val shored = inputs.step == SpotStep.WATER && inputs.draft?.water != null && SpotMapPanelMapper.nearby(inputs) == null
        return when {
            found != null -> SpotPlaceReducer.placed(inputs, found).copy(step = SpotStep.WATER)
            shored -> inputs.copy(step = SpotStep.NAME)
            else -> inputs
        }
    }

    /**
     * One step back. A spot that was moved goes back through the steps of the move, and out of them to its form with the
     * place and the water it had; from there back to the spot on the map, if the change started there. Out of the first
     * step leads only the way out of the map.
     */
    private fun back(inputs: SpotMapInputs): SpotMapInputs {
        val editing = inputs.editing
        return when (inputs.step) {
            SpotStep.PLACE -> {
                if (editing != null) inputs.unmoved().copy(step = SpotStep.NAME) else inputs
            }

            SpotStep.WATER -> {
                inputs.copy(step = SpotStep.PLACE)
            }

            SpotStep.NAME -> {
                when {
                    editing == null || inputs.beforeMove != null -> inputs.copy(step = SpotStep.WATER, saveError = null)
                    inputs.showing != null -> inputs.copy(editing = null, editedDrive = null).selecting(editing)
                    else -> inputs
                }
            }
        }
    }

    /** The place and the water from before the move; the name stays as it is now. */
    private fun SpotMapInputs.unmoved(): SpotMapInputs =
        copy(draft = beforeMove?.let { draft?.copy(pin = it.pin, water = it.water) } ?: draft, beforeMove = null)

    private fun save(
        inputs: SpotMapInputs,
        result: SpotMapResult.Saving,
    ): SpotMapInputs =
        when (result) {
            SpotMapResult.Saving.Started -> inputs.copy(saving = true, saveError = null)
            is SpotMapResult.Saving.Failed -> inputs.copy(saving = false, saveError = result.error)
        }
}

/** The map with [spotId] selected, and what was being changed let go of. */
internal fun SpotMapInputs.selecting(spotId: SpotId): SpotMapInputs = copy(selected = spotId, draft = null, saveError = null)
