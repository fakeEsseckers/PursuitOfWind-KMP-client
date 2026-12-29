package io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.model

import io.github.esseckers.pursuitofwind.core.location.MyLocationNotice
import io.github.esseckers.pursuitofwind.core.map.CatalogView
import io.github.esseckers.pursuitofwind.core.map.SpotMapUi
import io.github.esseckers.pursuitofwind.core.refresh.RefreshNotice
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spotpicker.domain.entity.SpotChangeEntity
import org.jetbrains.compose.resources.StringResource
import kotlin.time.Duration

/**
 * The MVI state of the spot picker: the catalog with the rider's choices on top.
 *
 * @property notice why the list may not be current, shown above it.
 * @property view whether the catalog shows as a list or on the map.
 * @property map the catalog on the map, once there is a catalog: the chosen spots stand out, the [mapSpot] most.
 * @property mapSpot the spot picked on the map, shown under it as in the list; null until one is picked.
 * @property baseMapFailed the map could not load, most likely without a connection; it says so, with a retry.
 * @property locationNotice what the rider has to know about their position: it is off for the app, or not available.
 * @property selectedCount how many spots are chosen. "Done" is offered once it is above zero: a rider cannot go on, or
 * save, without a spot.
 * @property changes what "Done" saves, in the order of the list: every spot whose choice differs from how it is followed.
 * @property saveError why the last save failed; cleared when the next one starts.
 * @property inputs what the reducer computes the rest from. The view does not read it.
 */
internal data class SpotPickerState(
    val content: Content = Content.Loading,
    val isRefreshing: Boolean = false,
    val notice: RefreshNotice? = null,
    val view: CatalogView = CatalogView.MAP,
    val map: SpotMapUi? = null,
    val mapSpot: PickSpotUi? = null,
    val baseMapFailed: Boolean = false,
    val locationNotice: MyLocationNotice? = null,
    val selectedCount: Int = 0,
    val changes: List<SpotChangeEntity> = emptyList(),
    val saving: Boolean = false,
    val saveError: StringResource? = null,
    val inputs: SpotPickerInputs = SpotPickerInputs(),
) {
    /** The map is on screen: the catalog is there, and the map is the view. */
    val showsMap: Boolean get() = view == CatalogView.MAP && map != null

    /** Whether "Done" would save anything. */
    val hasChanges: Boolean get() = changes.isNotEmpty()

    /** Whether "Done" is offered, and does anything: at least one spot is chosen. */
    val showDone: Boolean get() = selectedCount > 0

    /** Whether the "Create a new spot" button floats: with a catalog to add to, or an empty one, not while loading or failed. */
    val showAddSpot: Boolean get() = content is Content.Ready || content is Content.Empty

    sealed interface Content {
        data object Loading : Content

        /** The catalog has no spots. */
        data object Empty : Content

        /** Nothing cached to show, and the refresh failed. */
        data class Error(
            val message: StringResource,
        ) : Content

        /** The catalog, the spots added last first. */
        data class Ready(
            val spots: List<PickSpotUi>,
        ) : Content
    }
}

/**
 * A spot of the catalog as the picker shows it; [drive] can change in steps while [canShorten] or [canLengthen].
 * [coordinates] are where it is, for the rider to copy into a navigation app and see how long the drive is.
 */
internal data class PickSpotUi(
    val id: SpotId,
    val name: String,
    val coordinates: String,
    val selected: Boolean,
    val drive: Duration,
    val canShorten: Boolean,
    val canLengthen: Boolean,
)
