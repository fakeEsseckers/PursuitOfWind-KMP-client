package io.github.esseckers.pursuitofwind.feature.spotmap.presentation.mapper

import io.github.esseckers.pursuitofwind.core.map.MapCameraUi
import io.github.esseckers.pursuitofwind.core.map.SpotMapUi
import io.github.esseckers.pursuitofwind.core.map.SpotMarkerUi
import io.github.esseckers.pursuitofwind.core.refresh.RefreshNoticeMapper
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.engine.DecisionEngine
import io.github.esseckers.pursuitofwind.feature.spotmap.domain.entity.SpotMapSnapshotEntity
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotDraft
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapInputs
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapState
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapTitle
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotStep

/** Computes the map of spots from its inputs. Called by the reducer only. */
internal object SpotMapStateMapper {
    /** A tap this close to the pin is too close to tell which way the water lies. */
    const val MIN_WATER_METERS: Double = 5.0

    fun map(inputs: SpotMapInputs): SpotMapState {
        val state =
            SpotMapState(
                title =
                    when {
                        inputs.editing != null -> SpotMapTitle.CHANGE
                        inputs.showing != null -> SpotMapTitle.BROWSE
                        else -> SpotMapTitle.ADD
                    },
                panel = SpotMapPanelMapper.map(inputs),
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
            else -> inputs.editing == null || inputs.showing != null || inputs.beforeMove != null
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
}
