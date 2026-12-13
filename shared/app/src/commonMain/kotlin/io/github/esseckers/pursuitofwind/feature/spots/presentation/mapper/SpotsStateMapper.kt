package io.github.esseckers.pursuitofwind.feature.spots.presentation.mapper

import io.github.esseckers.pursuitofwind.core.map.CatalogView
import io.github.esseckers.pursuitofwind.core.map.MapCameraUi
import io.github.esseckers.pursuitofwind.core.map.MyPositionUi
import io.github.esseckers.pursuitofwind.core.map.SpotMapUi
import io.github.esseckers.pursuitofwind.core.map.SpotMarkerUi
import io.github.esseckers.pursuitofwind.core.refresh.RefreshNoticeMapper
import io.github.esseckers.pursuitofwind.core.ui.SPOT_DRIVE_STEPS
import io.github.esseckers.pursuitofwind.core.ui.message
import io.github.esseckers.pursuitofwind.data.model.MySpot
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.MySpotUi
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.RemovedSpot
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotEdit
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsInputs
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState.Content
import kotlin.time.Duration.Companion.minutes

/** Pure rules of the Spots tab: what it shows for its inputs, with the rider's unsaved changes on top of the cache. */
internal object SpotsStateMapper {
    /**
     * The tab for [inputs]. [previous] is the state they replace: the map model is built again only when the catalog,
     * the followed spots, the rider's position or the attempt differ from what it was built with, not on every change
     * (an edit, a tick).
     */
    fun map(
        inputs: SpotsInputs,
        previous: SpotsState? = null,
    ): SpotsState {
        val refresh = inputs.refresh
        val base =
            SpotsState(
                isRefreshing = refresh.refreshing,
                view = if (inputs.listFallback) CatalogView.LIST else inputs.view,
                baseMapFailed = inputs.baseMapFailed,
                locationNotice = inputs.location.notice,
                inputs = inputs,
            )
        val cached = inputs.cached ?: return base
        val listed =
            cached.value
                .filter { it.spot.id !in inputs.removing }
                .map { spotUi(it, inputs.edits[it.spot.id], restoring = it.spot.id in inputs.restoring, riderId = inputs.riderId) }
        // A spot coming back after "Undo" shows at once, in its place by name, until the cache holds it.
        val returning =
            inputs.restoring.values
                .filter { spot -> listed.none { it.id == spot.id } }
                .map(::returningUi)
        val spots = if (returning.isEmpty()) listed else (listed + returning).sortedBy { it.name }
        val error = refresh.shownError
        val content =
            when {
                spots.isNotEmpty() -> Content.Ready(spots)
                error != null && cached.updatedAt == null -> Content.Error(error.message())
                refresh.finished || cached.updatedAt != null -> Content.Empty
                else -> Content.Loading
            }
        val withMap = withMap(base.copy(content = content), spots.map { it.id }.toSet(), previous)
        return withMap.copy(
            // Cached spots win over an error: the list stays, with a notice above it.
            notice = if (content is Content.Ready) RefreshNoticeMapper.notice(error) else null,
        )
    }

    /**
     * [state] with its map: the catalog with the [followed] spots standing out, kept from [previous] while nothing it is
     * made of changed. The map is not current when either the followed spots or the catalog could not be refreshed.
     * Without a catalog to draw, once the refresh is over, the list is all there is to show.
     */
    private fun withMap(
        state: SpotsState,
        followed: Set<SpotId>,
        previous: SpotsState?,
    ): SpotsState {
        val inputs = state.inputs
        val unchanged =
            previous != null && previous.followedOnMap == followed &&
                previous.inputs.catalog === inputs.catalog && previous.inputs.baseMapAttempt == inputs.baseMapAttempt &&
                previous.inputs.location.position() == inputs.location.position()
        val map = if (unchanged) previous.map else catalogOnMap(inputs.catalog, followed, inputs.baseMapAttempt, inputs.location.position())
        val error = inputs.refresh.shownError ?: inputs.catalogError.takeUnless { inputs.refresh.refreshing }
        return state.copy(
            map = map,
            followedOnMap = followed,
            mapNotice = if (state.content is Content.Ready) RefreshNoticeMapper.notice(error) else null,
            view = if (map == null && inputs.refresh.finished) CatalogView.LIST else state.view,
        )
    }

    /** The whole catalog on the map, the followed spots standing out; it opens where every spot is in sight. */
    private fun catalogOnMap(
        catalog: List<Spot>,
        followed: Set<SpotId>,
        attempt: Int,
        position: MyPositionUi,
    ): SpotMapUi? =
        if (catalog.isEmpty()) {
            null
        } else {
            SpotMapUi(
                markers = catalog.map { SpotMarkerUi(it.id, it.name, it.location, followed = it.id in followed, selected = false) },
                start = MapCameraUi.showing(catalog.map { it.location }),
                attempt = attempt,
                position = position,
            )
        }

    private fun spotUi(
        spot: MySpot,
        edit: SpotEdit?,
        restoring: Boolean,
        riderId: String?,
    ): MySpotUi {
        val shown = edit ?: SpotEdit.of(spot)
        val drive = SPOT_DRIVE_STEPS.stepper(shown.driveMinutes)
        return MySpotUi(
            id = spot.spot.id,
            name = spot.spot.name,
            favorite = shown.favorite,
            drive = shown.driveMinutes.minutes,
            canShorten = drive.canDecrease,
            canLengthen = drive.canIncrease,
            saving = edit != null,
            restoring = restoring,
            mine = riderId != null && spot.spot.createdBy == riderId,
        )
    }

    /** A removed spot as it was, while it is followed again; it cannot change until it is. */
    private fun returningUi(spot: RemovedSpot): MySpotUi =
        MySpotUi(
            id = spot.id,
            name = spot.name,
            favorite = spot.favorite,
            drive = spot.drive,
            canShorten = false,
            canLengthen = false,
            saving = false,
            restoring = true,
            // It cannot change until it is followed again.
            mine = false,
        )
}
