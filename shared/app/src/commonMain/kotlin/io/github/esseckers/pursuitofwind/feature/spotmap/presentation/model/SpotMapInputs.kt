package io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model

import io.github.esseckers.pursuitofwind.core.link.PlaceReading
import io.github.esseckers.pursuitofwind.core.location.MyLocationState
import io.github.esseckers.pursuitofwind.core.refresh.RefreshStatus
import io.github.esseckers.pursuitofwind.core.ui.DEFAULT_SPOT_DRIVE_MINUTES
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.engine.model.Bearing
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spotmap.domain.entity.SpotMapSnapshotEntity

/**
 * What [SpotMapState] is computed from.
 *
 * @property snapshot the cached spots; null until it arrives.
 * @property editing the spot the rider changes; null while adding one.
 * @property showing the spot the map was opened on (from the spot's own screen): the camera starts on it and it is
 *   chosen as if its marker had been tapped; the map asks nothing about the rider's location on opening.
 * @property step where the rider is on the way to a spot; says nothing while the map only shows spots.
 * @property source how the rider says where the spot is: they change their mind between the two freely.
 * @property entry the text with the place, for [PlaceSource.COORDINATES].
 * @property draft the spot being placed or changed: its pin, water and name. Null until the rider has said where it is.
 * @property beforeMove the spot being changed as it was before the rider went to move it, for the way back.
 * @property selected the spot whose marker the rider tapped.
 * @property nearbyDismissed the rider wants a new spot at the pin although one is near it.
 * @property driveMinutes the drive to a new spot: the default, capped at the profile's longest drive once that is known.
 * @property driveChosen the rider set [driveMinutes]: the profile no longer changes it.
 * @property editedDrive the drive the rider moved the stepper to on the form that changes [editing]. Null until then:
 *   the form shows the drive stored for that spot, whatever arrives meanwhile, and "Save" leaves it as it is.
 * @property baseMapFailed the base map could not load: without it the map shows nothing, not even the spots.
 * @property baseMapAttempt how many times the rider asked to load the base map again.
 * @property location the rider's own position on the map: whether it shows, where the camera goes, and what to tell.
 */
internal data class SpotMapInputs(
    val snapshot: SpotMapSnapshotEntity? = null,
    val refresh: RefreshStatus = RefreshStatus(),
    val editing: SpotId? = null,
    val showing: SpotId? = null,
    val step: SpotStep = SpotStep.PLACE,
    val source: PlaceSource = PlaceSource.MAP,
    val entry: PlaceEntry = PlaceEntry(),
    val draft: SpotDraft? = null,
    val beforeMove: SpotDraft? = null,
    val selected: SpotId? = null,
    val nearbyDismissed: Boolean = false,
    val driveMinutes: Int = DEFAULT_SPOT_DRIVE_MINUTES,
    val driveChosen: Boolean = false,
    val editedDrive: Int? = null,
    val saving: Boolean = false,
    val saveError: AppError? = null,
    val baseMapFailed: Boolean = false,
    val baseMapAttempt: Int = 0,
    val location: MyLocationState = MyLocationState(),
) {
    /** The rider is adding a new spot, and not changing or looking at one they have. */
    val adding: Boolean get() = editing == null && showing == null

    /** The map only shows the rider's spots: nothing is being added or changed. */
    val browsing: Boolean get() = editing == null && showing != null

    /** The drive the form shows, in minutes: the new spot's, or that of the spot being changed. */
    val formDrive: Int
        get() = if (editing == null) driveMinutes else editedDrive ?: spot(editing)?.drive?.inWholeMinutes?.toInt() ?: driveMinutes

    /** The rider's spot [id] as cached. */
    fun spot(id: SpotId?): Spot? = snapshot?.spots?.firstOrNull { it.id == id }

    companion object {
        /** The map opened to change [editing], or to look at [showing]; to add a spot without either. */
        fun opened(
            editing: SpotId?,
            showing: SpotId?,
        ): SpotMapInputs =
            SpotMapInputs(
                editing = editing,
                showing = showing,
                selected = showing,
                // A spot to change has its place and its water already: the rider starts from the form with the rest.
                step = if (editing == null) SpotStep.PLACE else SpotStep.NAME,
            )
    }
}

/** The way to a spot, in order. */
internal enum class SpotStep {
    /** Where the rider launches. */
    PLACE,

    /** Where the water is from there. */
    WATER,

    /** What the spot is called and how long the drive to it takes. */
    NAME,
}

/** How the rider says where a spot is. */
internal enum class PlaceSource {
    /** They move the map until the pin stands on it. */
    MAP,

    /** They type or paste coordinates, a link or a message with either. */
    COORDINATES,
}

/**
 * The [text] a place is read from, and what it came to ([reading]). [version] changes when the text is set from outside
 * the field (pasted), so the field shows it. [nothingToPaste]: the rider asked to paste and nothing is copied.
 */
internal data class PlaceEntry(
    val text: String = "",
    val version: Int = 0,
    val reading: PlaceReading = PlaceReading.Unfinished,
    val nothingToPaste: Boolean = false,
) {
    val found: GeoPoint? get() = (reading as? PlaceReading.Found)?.point
}

/**
 * A spot being placed: its [pin], where its [water] lies (null until the rider taps it) and its [name]. [nameVersion]
 * changes when the name is set from outside the field (a spot to change), so the field shows it.
 */
internal data class SpotDraft(
    val pin: GeoPoint,
    val water: Bearing? = null,
    val name: String = "",
    val nameVersion: Int = 0,
)
