package io.github.esseckers.pursuitofwind.feature.spotmap.presentation.viewmodel

import io.github.esseckers.pursuitofwind.core.domain.mapper.GeoMapper
import io.github.esseckers.pursuitofwind.core.link.readPlace
import io.github.esseckers.pursuitofwind.core.location.MyLocationReducer
import io.github.esseckers.pursuitofwind.core.mvi.Reducer
import io.github.esseckers.pursuitofwind.core.ui.SPOT_DRIVE_STEPS
import io.github.esseckers.pursuitofwind.core.ui.assumedSpotDrive
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.engine.model.Bearing
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.mapper.SpotMapStateMapper
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.PlaceEntry
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.PlaceSource
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotDraft
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapInputs
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapState
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotStep

/**
 * Records each result in the state's inputs and computes the map from them.
 *
 * - A new spot goes through [SpotStep]s in order, and back again without losing what was said. A spot being changed
 *   starts at the last one and goes through the others only when the rider moves it.
 * - Each step hears only its own answers: a tap on the map says where the water is only while that is asked.
 * - While a save runs, the spot stays as it was sent. The name and the drive still change, as the fields show them, and
 *   a retry after a failure sends them.
 *
 * An equal map keeps its instance, so typing a name does not draw the map again.
 */
internal object SpotMapReducer : Reducer<SpotMapState, SpotMapResult> {
    /** A pin put this close to where it was did not move: the map only came back to it. */
    private const val SAME_PLACE_METERS = 1.0

    private const val COMPASS_POINT_DEG = 45.0

    private val WHITESPACE = Regex("\\s+")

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
                is SpotMapResult.Placing -> if (inputs.step == SpotStep.PLACE && !inputs.browsing) place(inputs, result) else inputs
                is SpotMapResult.Shoring -> if (inputs.step == SpotStep.WATER) shore(inputs, result) else inputs
                is SpotMapResult.Describing -> describe(inputs, result)
                is SpotMapResult.Stepping -> if (inputs.saving || inputs.browsing) inputs else step(inputs, result)
                is SpotMapResult.Choosing -> if (inputs.browsing) choose(inputs, result) else inputs
                is SpotMapResult.Saving -> save(inputs, result)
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

    private fun place(
        inputs: SpotMapInputs,
        result: SpotMapResult.Placing,
    ): SpotMapInputs =
        when (result) {
            is SpotMapResult.Placing.SourceChosen -> {
                inputs.copy(source = result.source)
            }

            is SpotMapResult.Placing.Placed -> {
                inputs.placedAt(result.point).copy(step = SpotStep.WATER)
            }

            is SpotMapResult.Placing.Typed -> {
                inputs.copy(entry = PlaceEntry(result.text, inputs.entry.version, readPlace(result.text)))
            }

            is SpotMapResult.Placing.Pasted -> {
                inputs.copy(entry = pasted(inputs.entry, result.text))
            }

            SpotMapResult.Placing.Adjusted -> {
                inputs.entry.found?.let { inputs.placedAt(it).copy(source = PlaceSource.MAP) } ?: inputs
            }
        }

    /** The field is one line, so a message with several becomes one. An empty clipboard leaves the text as it is. */
    private fun pasted(
        entry: PlaceEntry,
        text: String?,
    ): PlaceEntry {
        val line = text?.replace(WHITESPACE, " ")?.trim().orEmpty()
        return if (line.isEmpty()) entry.copy(nothingToPaste = true) else PlaceEntry(line, entry.version + 1, readPlace(line))
    }

    /**
     * Puts the pin at [point]; the water keeps its direction. The camera that was still to go to the rider stays with the
     * pin, and a spot near the new place is asked about anew.
     */
    private fun SpotMapInputs.placedAt(point: GeoPoint): SpotMapInputs {
        val still = copy(location = location.copy(centering = null, notice = null), saveError = null)
        val same = draft != null && GeoMapper.distanceMeters(draft.pin, point) < SAME_PLACE_METERS
        return if (same) still else still.copy(draft = draft?.copy(pin = point) ?: SpotDraft(pin = point), nearbyDismissed = false)
    }

    private fun shore(
        inputs: SpotMapInputs,
        result: SpotMapResult.Shoring,
    ): SpotMapInputs {
        // While a nearby spot is offered, the rider answers that first.
        val asked = SpotMapStateMapper.nearby(inputs) != null
        return when (result) {
            is SpotMapResult.Shoring.Tapped -> if (asked) inputs else tapped(inputs, result.point)
            is SpotMapResult.Shoring.SideChosen -> if (asked) inputs else inputs.withWater(Bearing(result.side.ordinal * COMPASS_POINT_DEG))
            SpotMapResult.Shoring.AddedHere -> inputs.copy(nearbyDismissed = true)
        }
    }

    /** The water lies towards the tap, unless it is too close to the pin to say. */
    private fun tapped(
        inputs: SpotMapInputs,
        point: GeoPoint,
    ): SpotMapInputs {
        val pin = inputs.draft?.pin ?: return inputs
        val farEnough = GeoMapper.distanceMeters(pin, point) >= SpotMapStateMapper.MIN_WATER_METERS
        return if (farEnough) inputs.withWater(GeoMapper.bearing(pin, point)) else inputs
    }

    private fun SpotMapInputs.withWater(water: Bearing): SpotMapInputs = copy(draft = draft?.copy(water = water))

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
                    inputs.copy(step = SpotStep.PLACE, source = PlaceSource.MAP, beforeMove = inputs.draft)
                } else {
                    inputs
                }
            }
        }

    /** The next step, once this one has its answer. The place on the map has a button of its own, which says where. */
    private fun forward(inputs: SpotMapInputs): SpotMapInputs {
        val found = inputs.entry.found.takeIf { inputs.step == SpotStep.PLACE && inputs.source == PlaceSource.COORDINATES }
        val shored = inputs.step == SpotStep.WATER && inputs.draft?.water != null && SpotMapStateMapper.nearby(inputs) == null
        return when {
            found != null -> inputs.placedAt(found).copy(step = SpotStep.WATER)
            shored -> inputs.copy(step = SpotStep.NAME)
            else -> inputs
        }
    }

    /**
     * One step back. A spot being changed goes back to its form as it was before the move, and from the form back to the
     * spot on the map, if the change started there. Out of the first step leads only the way out of the map.
     */
    private fun back(inputs: SpotMapInputs): SpotMapInputs {
        val editing = inputs.editing
        return when (inputs.step) {
            SpotStep.PLACE -> {
                if (editing != null) inputs.copy(step = SpotStep.NAME, draft = inputs.beforeMove ?: inputs.draft) else inputs
            }

            SpotStep.WATER -> {
                inputs.copy(step = SpotStep.PLACE)
            }

            SpotStep.NAME -> {
                when {
                    editing == null -> inputs.copy(step = SpotStep.WATER, saveError = null)
                    inputs.showing != null -> select(inputs.copy(editing = null, editedDrive = null), editing)
                    else -> inputs
                }
            }
        }
    }

    private fun choose(
        inputs: SpotMapInputs,
        result: SpotMapResult.Choosing,
    ): SpotMapInputs =
        when (result) {
            is SpotMapResult.Choosing.Selected -> {
                select(inputs, result.spotId)
            }

            SpotMapResult.Choosing.EditStarted -> {
                inputs.spot(inputs.selected)?.let {
                    inputs.copy(
                        editing = it.id,
                        step = SpotStep.NAME,
                        draft = SpotMapStateMapper.draftOf(it, version = 1),
                        beforeMove = null,
                        selected = null,
                        saveError = null,
                        editedDrive = null,
                    )
                } ?: inputs
            }
        }

    /** Selects [spotId], and lets go of what was being changed. */
    private fun select(
        inputs: SpotMapInputs,
        spotId: SpotId,
    ): SpotMapInputs = inputs.copy(selected = spotId, draft = null, saveError = null)

    /** Another attempt clears the failure until it fails again, so the message does not stay over a map that loads. */
    private fun baseMap(
        inputs: SpotMapInputs,
        result: SpotMapResult.BaseMap,
    ): SpotMapInputs =
        when (result) {
            is SpotMapResult.BaseMap.Loaded -> inputs.copy(baseMapFailed = !result.loaded)
            SpotMapResult.BaseMap.Retried -> inputs.copy(baseMapFailed = false, baseMapAttempt = inputs.baseMapAttempt + 1)
        }

    private fun save(
        inputs: SpotMapInputs,
        result: SpotMapResult.Saving,
    ): SpotMapInputs =
        when (result) {
            SpotMapResult.Saving.Started -> inputs.copy(saving = true, saveError = null)
            is SpotMapResult.Saving.Failed -> inputs.copy(saving = false, saveError = result.error)
        }
}
