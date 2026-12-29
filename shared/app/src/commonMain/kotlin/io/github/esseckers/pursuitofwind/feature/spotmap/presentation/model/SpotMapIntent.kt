package io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model

import io.github.esseckers.pursuitofwind.core.location.MyLocationIntent
import io.github.esseckers.pursuitofwind.core.ui.Compass
import io.github.esseckers.pursuitofwind.core.ui.Step
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.engine.model.SpotId

/** What the rider can ask of the map of spots. */
internal sealed interface SpotMapIntent {
    /** What the rider says about the spot being placed or changed; each step hears its own. */
    sealed interface Answer : SpotMapIntent

    /** Say where the spot is another way: on the map, or by coordinates. */
    data class ChooseSource(
        val source: PlaceSource,
    ) : Answer

    /** "I launch here": [point] is the place under the pin. */
    data class PlaceHere(
        val point: GeoPoint,
    ) : Answer

    /** The text typed to read the place from. */
    data class TypePlace(
        val text: String,
    ) : Answer

    /** Read the place from what the rider copied. */
    data object PastePlace : SpotMapIntent

    /** Go to the place found in the text and set the pin by hand. */
    data object AdjustOnMap : Answer

    /** On to the next step, once this one has its answer: the place found, or the water. */
    data object Next : SpotMapIntent

    /** One step back; the first one is left by leaving the map ([SpotMapState.canGoBack]). */
    data object Back : SpotMapIntent

    /** A tap on the map while the water is asked for: it lies this way from the pin. */
    data class TapWater(
        val point: GeoPoint,
    ) : Answer

    /** The water lies to the [side] of the pin, for a rider who does not see the map. */
    data class ChooseWater(
        val side: Compass,
    ) : Answer

    /** A tap on [spotId]'s marker: select it, unless a spot is being placed. */
    data class SelectSpot(
        val spotId: SpotId,
    ) : SpotMapIntent

    /** The name typed for the spot being placed. */
    data class Rename(
        val name: String,
    ) : Answer

    /** Moves the drive to the spot one [step] longer or shorter. */
    data class ChangeDrive(
        val step: Step,
    ) : Answer

    /** A spot already near the pin is not the one: add a new spot here after all. */
    data object AddHere : Answer

    /** The spot near the pin is the one: there is nothing to add. */
    data object UseNearby : SpotMapIntent

    /** Change the selected spot. */
    data object EditSelected : SpotMapIntent

    /** Say again where the spot being changed is, and where its water is. */
    data object MovePlace : SpotMapIntent

    /** Save the spot being placed or changed. */
    data object Save : SpotMapIntent

    /** Fetch the spots again after a fetch that failed; also loads the base map again if it did not load. */
    data object Refresh : SpotMapIntent

    /** The base map loaded ([loaded]), or could not load, most likely without a connection. */
    data class BaseMap(
        val loaded: Boolean,
    ) : SpotMapIntent

    /** Load the base map again. */
    data object RetryBaseMap : SpotMapIntent

    /** Something about the rider's own position on the map: the button, its notice, the camera going to them. */
    data class Location(
        val intent: MyLocationIntent,
    ) : SpotMapIntent
}
