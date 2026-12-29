package io.github.esseckers.pursuitofwind.feature.spotmap.presentation.viewmodel

import io.github.esseckers.pursuitofwind.core.domain.mapper.GeoMapper
import io.github.esseckers.pursuitofwind.core.link.readPlace
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.engine.model.Bearing
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.mapper.SpotMapPanelMapper
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.mapper.SpotMapStateMapper
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.PlaceEntry
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.PlaceSource
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotDraft
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapInputs
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotStep

/** The first two steps of the form: where the pin stands and which way the water lies from it. */
internal object SpotPlaceReducer {
    /** A pin put this close to where it was did not move: the map only came back to it. */
    private const val SAME_PLACE_METERS = 1.0

    private const val COMPASS_POINT_DEG = 45.0

    private val WHITESPACE = Regex("\\s+")

    fun place(
        inputs: SpotMapInputs,
        result: SpotMapResult.Placing,
    ): SpotMapInputs =
        when (result) {
            is SpotMapResult.Placing.SourceChosen -> {
                inputs.copy(source = result.source)
            }

            is SpotMapResult.Placing.Placed -> {
                placed(inputs, result.point).copy(step = SpotStep.WATER)
            }

            is SpotMapResult.Placing.Typed -> {
                inputs.copy(entry = PlaceEntry(result.text, inputs.entry.version, readPlace(result.text)))
            }

            is SpotMapResult.Placing.Pasted -> {
                inputs.copy(entry = pasted(inputs.entry, result.text))
            }

            SpotMapResult.Placing.Adjusted -> {
                inputs.entry.found?.let { placed(inputs, it).copy(source = PlaceSource.MAP) } ?: inputs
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
    fun placed(
        inputs: SpotMapInputs,
        point: GeoPoint,
    ): SpotMapInputs {
        val draft = inputs.draft
        val still = inputs.copy(location = inputs.location.copy(centering = null, notice = null), saveError = null)
        val same = draft != null && GeoMapper.distanceMeters(draft.pin, point) < SAME_PLACE_METERS
        return if (same) still else still.copy(draft = draft?.copy(pin = point) ?: SpotDraft(pin = point), nearbyDismissed = false)
    }

    fun shore(
        inputs: SpotMapInputs,
        result: SpotMapResult.Shoring,
    ): SpotMapInputs {
        // While a nearby spot is offered, the rider answers that first.
        val asked = SpotMapPanelMapper.nearby(inputs) != null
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
}
