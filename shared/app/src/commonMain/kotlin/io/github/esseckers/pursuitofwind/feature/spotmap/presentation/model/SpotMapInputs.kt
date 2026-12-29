package io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model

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
 * @property editOnly the map was opened to change [editing] (from the Spots tab): it stays on that spot, and back is
 *   the way out.
 * @property showing the spot the map was opened on (from the spot's own screen): the camera starts on it and it is
 *   chosen as if its marker had been tapped; the map asks nothing about the rider's location on opening.
 * @property draft the spot being placed or changed: its pin, water and name.
 * @property selected the spot whose marker the rider tapped.
 * @property nearbyDismissed the rider wants a new spot at the pin although one is near it.
 * @property driveMinutes the drive to a new spot: the default, capped at the profile's longest drive once that is known.
 * @property driveChosen the rider set [driveMinutes]: the profile no longer changes it.
 * @property editedDrive the drive the rider moved the stepper to on the form that changes [editing]. Null until then:
 *   the form shows the drive stored for that spot, whatever arrives meanwhile, and "Save" sends that one.
 * @property baseMapFailed the base map could not load: without it the map shows nothing, not even the spots.
 * @property baseMapAttempt how many times the rider asked to load the base map again.
 * @property location the rider's own position on the map: whether it shows, where the camera goes, and what to tell.
 */
internal data class SpotMapInputs(
    val snapshot: SpotMapSnapshotEntity? = null,
    val refresh: RefreshStatus = RefreshStatus(),
    val editing: SpotId? = null,
    val editOnly: Boolean = false,
    val showing: SpotId? = null,
    val draft: SpotDraft? = null,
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
    /** The drive the form shows and "Save" sends, in minutes: the new spot's, or that of the spot being changed. */
    val formDrive: Int
        get() = if (editing == null) driveMinutes else editedDrive ?: spot(editing)?.drive?.inWholeMinutes?.toInt() ?: driveMinutes

    /** The rider's spot [id] as cached. */
    fun spot(id: SpotId?): Spot? = snapshot?.spots?.firstOrNull { it.id == id }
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
