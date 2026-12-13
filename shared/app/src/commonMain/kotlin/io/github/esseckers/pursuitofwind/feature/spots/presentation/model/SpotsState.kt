package io.github.esseckers.pursuitofwind.feature.spots.presentation.model

import io.github.esseckers.pursuitofwind.core.location.MyLocationNotice
import io.github.esseckers.pursuitofwind.core.map.CatalogView
import io.github.esseckers.pursuitofwind.core.map.SpotMapUi
import io.github.esseckers.pursuitofwind.core.refresh.RefreshNotice
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import org.jetbrains.compose.resources.StringResource
import kotlin.time.Duration

/**
 * The MVI state of the Spots tab: the followed spots with the rider's unsaved changes on top.
 *
 * @property notice why the list may not be current, shown above it.
 * @property view how the followed spots show: on the map (first) or as the list. It is the list by itself when the base
 * map could not load and the rider has not chosen a view.
 * @property map the whole catalog on the map, the followed spots standing out; null until the catalog is cached.
 * @property mapNotice why the map may not be current: the followed spots or the catalog could not be refreshed. The
 * list's [notice] is the followed spots' alone.
 * @property followedOnMap the followed spots the [map] was made with, so it is built again only when they or the
 * catalog change.
 * @property baseMapFailed the map could not load, most likely without a connection; it says so, with a retry.
 * @property locationNotice what the rider has to know about their position: it is off for the app, or not available.
 * @property inputs what the reducer computes the rest from. The view does not read it.
 */
internal data class SpotsState(
    val content: Content = Content.Loading,
    val isRefreshing: Boolean = false,
    val notice: RefreshNotice? = null,
    val view: CatalogView = CatalogView.MAP,
    val map: SpotMapUi? = null,
    val mapNotice: RefreshNotice? = null,
    val followedOnMap: Set<SpotId> = emptySet(),
    val baseMapFailed: Boolean = false,
    val locationNotice: MyLocationNotice? = null,
    val inputs: SpotsInputs = SpotsInputs(),
) {
    /**
     * Whether the switch between the map and the list is offered: once the followed spots are known, whether the rider
     * follows some or none (the catalog is on the map either way; the list of none is its empty state).
     */
    val showSwitch: Boolean get() = content is Content.Ready || content is Content.Empty

    /**
     * "Add spots" floats over the tab. With no spots and the list shown, the empty message offers the same action, so the
     * button would be a second one; over the map nothing else does.
     */
    val showsAddSpots: Boolean get() = content !is Content.Empty || view == CatalogView.MAP

    /** The map is on screen: the switch is offered, the map is the view and its catalog is there to draw. */
    val showsMap: Boolean get() = showSwitch && view == CatalogView.MAP && map != null

    /** The map is the view but there is no catalog to draw yet: the tab shows a placeholder, not the list for a moment. */
    val mapPending: Boolean get() = view == CatalogView.MAP && map == null

    sealed interface Content {
        data object Loading : Content

        /** The rider follows no spot: the map still shows the catalog, the list says there is none. */
        data object Empty : Content

        /** Nothing cached to show, and the refresh failed. */
        data class Error(
            val message: StringResource,
        ) : Content

        /** The followed spots by name. */
        data class Ready(
            val spots: List<MySpotUi>,
        ) : Content
    }
}

/**
 * A followed spot as the tab shows it. [saving] is true while a change the rider made has not reached the cache yet,
 * [restoring] while the spot comes back after "Undo"; [drive] changes in steps while [canShorten] or [canLengthen].
 * [mine] when the rider added it, so they can change it on the map.
 */
internal data class MySpotUi(
    val id: SpotId,
    val name: String,
    val favorite: Boolean,
    val drive: Duration,
    val canShorten: Boolean,
    val canLengthen: Boolean,
    val saving: Boolean,
    val restoring: Boolean,
    val mine: Boolean,
)
