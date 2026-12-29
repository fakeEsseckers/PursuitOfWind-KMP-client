package io.github.esseckers.pursuitofwind.feature.spotmap.presentation.mapper

import io.github.esseckers.pursuitofwind.core.domain.mapper.GeoMapper
import io.github.esseckers.pursuitofwind.core.link.PlaceReading
import io.github.esseckers.pursuitofwind.core.ui.Compass
import io.github.esseckers.pursuitofwind.core.ui.SPOT_DRIVE_STEPS
import io.github.esseckers.pursuitofwind.core.ui.message
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.PlaceEntry
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.PlaceProblem
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.PlaceSource
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotDraft
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapInputs
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapPanel
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotStep
import kotlin.math.roundToInt

/** Computes the panel over the map: what the step asks, or the spot that is selected. Called by the reducer only. */
internal object SpotMapPanelMapper {
    /** A spot this close to a new pin is offered instead of adding another one at the same beach. */
    const val NEARBY_METERS: Double = 1_000.0

    /** Distances to a nearby spot are rounded to tens of metres. */
    private const val ROUND_METERS = 10

    fun map(inputs: SpotMapInputs): SpotMapPanel? {
        val draft = inputs.draft
        return when {
            inputs.browsing -> inputs.spot(inputs.selected)?.let { SpotMapPanel.Selected(it.name) }
            inputs.step == SpotStep.PLACE -> placePanel(inputs)
            else -> draft?.let { nearbyPanel(inputs, it) ?: draftPanel(inputs, it) }
        }
    }

    private fun placePanel(inputs: SpotMapInputs): SpotMapPanel.Place {
        val entry = inputs.entry
        return when (inputs.source) {
            PlaceSource.MAP -> SpotMapPanel.PlaceOnMap(pin = inputs.draft?.pin)
            PlaceSource.COORDINATES -> SpotMapPanel.PlaceByText(entry.text, entry.version, entry.found, problem(entry))
        }
    }

    private fun problem(entry: PlaceEntry): PlaceProblem? =
        when {
            entry.nothingToPaste -> PlaceProblem.NOTHING_TO_PASTE
            entry.reading == PlaceReading.LinkWithoutPlace -> PlaceProblem.LINK_WITHOUT_PLACE
            entry.reading == PlaceReading.NoPlace -> PlaceProblem.NO_PLACE
            else -> null
        }

    /** The question about a spot at the same beach, before anything else about the new one. */
    private fun nearbyPanel(
        inputs: SpotMapInputs,
        draft: SpotDraft,
    ): SpotMapPanel.Nearby? =
        nearby(inputs)?.let { SpotMapPanel.Nearby(it.name, roundedMeters(GeoMapper.distanceMeters(draft.pin, it.location))) }

    private fun draftPanel(
        inputs: SpotMapInputs,
        draft: SpotDraft,
    ): SpotMapPanel =
        if (inputs.step == SpotStep.WATER) {
            SpotMapPanel.Water(draft.water?.let { Compass.of(it.degrees) })
        } else {
            SpotMapPanel.Details(
                name = draft.name,
                nameVersion = draft.nameVersion,
                drive = SPOT_DRIVE_STEPS.stepper(inputs.formDrive),
                editing = inputs.editing != null,
                canSave = draft.water != null && draft.name.isNotBlank() && !inputs.saving,
                saving = inputs.saving,
                error = inputs.saveError?.message(),
            )
        }

    private fun roundedMeters(meters: Double): Int = (meters / ROUND_METERS).roundToInt() * ROUND_METERS

    /**
     * The spot nearest to the pin of a new spot, if one is close enough to be the same beach; null once dismissed. Asked
     * right after the place only: spots that arrive later do not take the name out of the rider's hands.
     */
    fun nearby(inputs: SpotMapInputs): Spot? {
        val pin = inputs.draft?.pin?.takeIf { inputs.step == SpotStep.WATER }
        if (pin == null || !inputs.adding || inputs.nearbyDismissed) return null
        return inputs.snapshot
            ?.spots
            .orEmpty()
            .map { it to GeoMapper.distanceMeters(pin, it.location) }
            .filter { (_, meters) -> meters <= NEARBY_METERS }
            .minByOrNull { (_, meters) -> meters }
            ?.first
    }
}
