package io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model

import io.github.esseckers.pursuitofwind.core.location.MyLocationNotice
import io.github.esseckers.pursuitofwind.core.map.SpotMapUi
import io.github.esseckers.pursuitofwind.core.refresh.RefreshNotice
import io.github.esseckers.pursuitofwind.core.ui.Compass
import io.github.esseckers.pursuitofwind.core.ui.StepperUi
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import org.jetbrains.compose.resources.StringResource

/**
 * The MVI state of the map of spots: what the map draws and the panel under it.
 *
 * @property map null until the spots arrive, so the map opens where it should.
 * @property panel what the rider does next; null when there is nothing to say (the map was opened on a spot that is gone).
 * @property progress the step a rider who adds a spot is on; null for the ones that change or look at one.
 * @property canGoBack back means one step back, and not leaving the map.
 * @property notice why the spots on the map may not be current.
 * @property baseMapFailed the map could not load, most likely without a connection; it says so, with a retry.
 * @property locationNotice what the rider has to know about their position: it is off for the app, or not available.
 * @property inputs what the reducer computes the rest from. The view does not read it.
 */
internal data class SpotMapState(
    val map: SpotMapUi? = null,
    val title: SpotMapTitle = SpotMapTitle.ADD,
    val panel: SpotMapPanel? = SpotMapPanel.PlaceOnMap(pin = null),
    val progress: SpotStep? = SpotStep.PLACE,
    val canGoBack: Boolean = false,
    val notice: RefreshNotice? = null,
    val baseMapFailed: Boolean = false,
    val locationNotice: MyLocationNotice? = null,
    val inputs: SpotMapInputs = SpotMapInputs(),
)

/** What the map is open for. */
internal enum class SpotMapTitle {
    ADD,
    CHANGE,
    BROWSE,
}

/** The panel under the map: what the rider does next. */
internal sealed interface SpotMapPanel {
    /** Where the spot is: one of two ways to say it. */
    sealed interface Place : SpotMapPanel

    /**
     * The rider moves the map under the pin that stands still. [pin] is the place they said before, which the map goes
     * back to; null for the first time.
     */
    data class PlaceOnMap(
        val pin: GeoPoint?,
    ) : Place

    /**
     * The rider types or pastes a text with the place. [version] changes when [text] is set from outside the field.
     * [found] is the place in it; without one, [problem] says why, once there is something to say.
     */
    data class PlaceByText(
        val text: String,
        val version: Int,
        val found: GeoPoint?,
        val problem: PlaceProblem?,
    ) : Place

    /** The pin is [meters] from [name]: is it that spot, or a new one after all? */
    data class Nearby(
        val name: String,
        val meters: Int,
    ) : SpotMapPanel

    /** Where the water is from the pin: null until the rider taps it, and then it can be tapped again. */
    data class Water(
        val water: Compass?,
    ) : SpotMapPanel

    /**
     * The name and the drive from home, of a new spot or of one being changed ([editing]), which can also be moved from
     * here. [canSave] once there is a name.
     */
    data class Details(
        val name: String,
        val nameVersion: Int,
        val drive: StepperUi,
        val editing: Boolean,
        val canSave: Boolean,
        val saving: Boolean,
        val error: StringResource?,
    ) : SpotMapPanel

    /** The spot whose marker the rider tapped, with the way to change it. */
    data class Selected(
        val name: String,
    ) : SpotMapPanel
}

/** Why no place was found in the rider's text. */
internal enum class PlaceProblem {
    /** There is a link, and it does not say where it leads. The app cannot follow it, so the rider gets the numbers. */
    LINK_WITHOUT_PLACE,

    /** There are no coordinates in the text. */
    NO_PLACE,

    /** The rider asked to paste, and nothing is copied. */
    NOTHING_TO_PASTE,
}
