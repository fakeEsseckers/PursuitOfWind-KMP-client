package io.github.esseckers.pursuitofwind.feature.spotmap.presentation.mapper

import io.github.esseckers.pursuitofwind.core.domain.mapper.GeoMapper
import io.github.esseckers.pursuitofwind.core.link.PlaceReading
import io.github.esseckers.pursuitofwind.core.map.MapCameraUi
import io.github.esseckers.pursuitofwind.core.map.SpotMapUi
import io.github.esseckers.pursuitofwind.core.map.SpotMarkerUi
import io.github.esseckers.pursuitofwind.core.refresh.RefreshNoticeMapper
import io.github.esseckers.pursuitofwind.core.ui.Compass
import io.github.esseckers.pursuitofwind.core.ui.SPOT_DRIVE_STEPS
import io.github.esseckers.pursuitofwind.core.ui.message
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.engine.DecisionEngine
import io.github.esseckers.pursuitofwind.feature.spotmap.domain.entity.SpotMapSnapshotEntity
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.PlaceEntry
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.PlaceProblem
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.PlaceSource
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotDraft
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapInputs
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapPanel
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapState
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapTitle
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotStep
import kotlin.math.roundToInt

/** Computes the map of spots from its inputs. Called by the reducer only. */
internal object SpotMapStateMapper {
    /** A spot this close to a new pin is offered instead of adding another one at the same beach. */
    const val NEARBY_METERS: Double = 1_000.0

    /** A tap this close to the pin is too close to tell which way the water lies. */
    const val MIN_WATER_METERS: Double = 5.0

    /** Distances to a nearby spot are rounded to tens of metres. */
    private const val ROUND_METERS = 10

    fun map(inputs: SpotMapInputs): SpotMapState {
        val state =
            SpotMapState(
                title =
                    when {
                        inputs.editing != null -> SpotMapTitle.CHANGE
                        inputs.showing != null -> SpotMapTitle.BROWSE
                        else -> SpotMapTitle.ADD
                    },
                panel = panel(inputs),
                progress = inputs.step.takeIf { inputs.adding },
                canGoBack = canGoBack(inputs),
                notice = RefreshNoticeMapper.notice(inputs.refresh.shownError),
                baseMapFailed = inputs.baseMapFailed,
                locationNotice = inputs.location.notice,
                inputs = inputs,
            )
        return inputs.snapshot?.let { state.copy(map = mapUi(inputs, it)) } ?: state
    }

    private fun mapUi(
        inputs: SpotMapInputs,
        snapshot: SpotMapSnapshotEntity,
    ): SpotMapUi {
        // While the rider says where the spot is, the pin stands still over the map and the screen draws it.
        val placed = inputs.draft.takeIf { inputs.step != SpotStep.PLACE && !inputs.browsing }
        val markers =
            snapshot.spots
                // The spot being changed shows as the pin.
                .filter { it.id != inputs.editing }
                .map { SpotMarkerUi(it.id, it.name, it.location, selected = it.id == inputs.selected) }
        return SpotMapUi(
            markers = markers,
            pin = placed?.pin,
            water = placed?.water,
            sectors = placed?.water?.let(DecisionEngine::sectorsFacing),
            start = start(inputs, snapshot),
            attempt = inputs.baseMapAttempt,
            position = inputs.location.position(),
            pickable = inputs.browsing,
        )
    }

    /** Whether back leads to a step before this one. A save in flight is not a step to go back from: back leaves it. */
    private fun canGoBack(inputs: SpotMapInputs): Boolean =
        when {
            inputs.saving || inputs.browsing -> false
            inputs.step == SpotStep.PLACE -> inputs.editing != null
            inputs.step == SpotStep.WATER -> true
            else -> inputs.editing == null || inputs.showing != null
        }

    /** The spot nearest to the pin of a new spot, if one is close enough to be the same beach; null once dismissed. */
    fun nearby(inputs: SpotMapInputs): Spot? {
        val pin = inputs.draft?.pin
        if (pin == null || !inputs.adding || inputs.nearbyDismissed) return null
        return inputs.snapshot
            ?.spots
            .orEmpty()
            .map { it to GeoMapper.distanceMeters(pin, it.location) }
            .filter { (_, meters) -> meters <= NEARBY_METERS }
            .minByOrNull { (_, meters) -> meters }
            ?.first
    }

    /** The draft to change [spot] from: it as it is now. */
    fun draftOf(
        spot: Spot,
        version: Int,
    ): SpotDraft = SpotDraft(pin = spot.location, water = spot.water, name = spot.name, nameVersion = version)

    /**
     * Where the map opens: at the spot being placed, changed or shown, otherwise with every spot of the rider in sight;
     * the whole world without any.
     */
    private fun start(
        inputs: SpotMapInputs,
        snapshot: SpotMapSnapshotEntity,
    ): MapCameraUi {
        val focus = inputs.draft?.pin ?: inputs.spot(inputs.editing ?: inputs.showing)?.location
        return focus?.let { MapCameraUi(it, MapCameraUi.SPOT_ZOOM) } ?: MapCameraUi.showing(snapshot.spots.map { it.location })
    }

    private fun panel(inputs: SpotMapInputs): SpotMapPanel? {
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
}
