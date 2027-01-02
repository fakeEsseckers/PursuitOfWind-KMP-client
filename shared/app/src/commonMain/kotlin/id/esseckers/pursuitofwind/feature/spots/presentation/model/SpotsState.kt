package id.esseckers.pursuitofwind.feature.spots.presentation.model

import id.esseckers.pursuitofwind.core.map.MapWindUi
import id.esseckers.pursuitofwind.core.refresh.RefreshNotice
import id.esseckers.pursuitofwind.data.model.GeoPoint
import id.esseckers.pursuitofwind.engine.model.SpotId
import org.jetbrains.compose.resources.StringResource
import kotlin.time.Duration

/**
 * The MVI state of the Spots tab: the rider's spots, without one being removed and with one coming back.
 *
 * @property tab which of the two lists is shown.
 * @property removal the spot the rider is asked about before it is deleted.
 * @property isRefreshing the rider pulled the list down and it is being fetched. A fetch the tab makes on its own is silent.
 * @property notice why the list may not be current, shown above it.
 * @property inputs what the reducer computes the rest from. The view does not read it.
 */
internal data class SpotsState(
    val tab: SpotsTab = SpotsTab.IN_FORECAST,
    val content: Content = Content.Loading,
    val isRefreshing: Boolean = false,
    val notice: RefreshNotice? = null,
    val removal: RemovalUi? = null,
    val inputs: SpotsInputs = SpotsInputs(),
) {
    /**
     * "Add a spot" floats over the tab. Without spots the message offers the same action, so the button would be a second
     * one.
     */
    val showsAddSpot: Boolean get() = content !is Content.Empty

    /** The two lists are there to turn between once there is a spot in one of them. */
    val showsTabs: Boolean get() = content is Content.Ready || content == Content.NoneInForecast

    sealed interface Content {
        data object Loading : Content

        /** The rider has no spot yet. */
        data object Empty : Content

        /** Nothing cached to show, and the refresh failed. */
        data class Error(
            val message: StringResource,
        ) : Content

        /** The rider has spots, and none of them is in the forecast. */
        data object NoneInForecast : Content

        /** The spots of the shown tab, by name. */
        data class Ready(
            val spots: List<MySpotUi>,
        ) : Content
    }
}

/** The spot the rider asked to delete, before they confirm it. */
internal data class RemovalUi(
    val id: SpotId,
    val name: String,
)

/**
 * A spot as the tab shows it: where it is on its small map with the [wind] there now, null without a forecast of this hour,
 * and whether Today counts it ([inForecast]). [saving] is true while a change the rider made has not reached the cache
 * yet, [restoring] while the spot comes back after "Undo"; [drive] changes in steps while [canShorten] or [canLengthen].
 */
internal data class MySpotUi(
    val id: SpotId,
    val name: String,
    val location: GeoPoint,
    val inForecast: Boolean,
    val drive: Duration,
    val canShorten: Boolean,
    val canLengthen: Boolean,
    val saving: Boolean,
    val restoring: Boolean,
    val wind: MapWindUi? = null,
)
