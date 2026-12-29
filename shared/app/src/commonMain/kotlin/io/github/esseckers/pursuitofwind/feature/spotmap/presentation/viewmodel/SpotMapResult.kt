package io.github.esseckers.pursuitofwind.feature.spotmap.presentation.viewmodel

import io.github.esseckers.pursuitofwind.core.location.MyLocationResult
import io.github.esseckers.pursuitofwind.core.ui.Compass
import io.github.esseckers.pursuitofwind.core.ui.Step
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spotmap.domain.entity.SpotMapSnapshotEntity
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.PlaceSource

/** What happened on the map of spots, for [SpotMapReducer]. */
internal sealed interface SpotMapResult {
    /** Something about the spot being placed or changed. */
    sealed interface Form : SpotMapResult

    data class DataChanged(
        val snapshot: SpotMapSnapshotEntity,
    ) : SpotMapResult

    data object RefreshStarted : SpotMapResult

    data class RefreshFinished(
        val error: AppError?,
    ) : SpotMapResult

    /** The rider's own position on the map: asked for, answered, centered on. */
    data class Location(
        val result: MyLocationResult,
    ) : SpotMapResult

    /** The base map under the spots: whether it loaded, and another attempt to load it. */
    sealed interface BaseMap : SpotMapResult {
        data class Loaded(
            val loaded: Boolean,
        ) : BaseMap

        data object Retried : BaseMap
    }

    /** The rider says where the spot is. */
    sealed interface Placing : Form {
        data class SourceChosen(
            val source: PlaceSource,
        ) : Placing

        data class Placed(
            val point: GeoPoint,
        ) : Placing

        data class Typed(
            val text: String,
        ) : Placing

        /** What was copied; null when there is nothing. */
        data class Pasted(
            val text: String?,
        ) : Placing

        data object Adjusted : Placing
    }

    /** The rider says where the water is, and whether the spot is new after all. */
    sealed interface Shoring : Form {
        data class Tapped(
            val point: GeoPoint,
        ) : Shoring

        data class SideChosen(
            val side: Compass,
        ) : Shoring

        data object AddedHere : Shoring
    }

    /** The rider fills in the rest. These change while a save runs, too. */
    sealed interface Describing : Form {
        data class Renamed(
            val name: String,
        ) : Describing

        data class DriveChanged(
            val step: Step,
        ) : Describing
    }

    /** The rider goes between the steps. */
    sealed interface Stepping : Form {
        data object Forward : Stepping

        data object Back : Stepping

        data object MoveStarted : Stepping
    }

    /** The rider picks one of their spots, or starts to change it. */
    sealed interface Choosing : SpotMapResult {
        data class Selected(
            val spotId: SpotId,
        ) : Choosing

        data object EditStarted : Choosing
    }

    /** A save: started, or failed. Success closes the map. */
    sealed interface Saving : Form {
        data object Started : Saving

        data class Failed(
            val error: AppError,
        ) : Saving
    }
}
