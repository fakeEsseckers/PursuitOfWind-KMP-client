package io.github.esseckers.pursuitofwind.feature.today.presentation.model

import io.github.esseckers.pursuitofwind.core.ui.DayLabel
import io.github.esseckers.pursuitofwind.core.ui.TimeRange
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.data.model.WindUnit
import io.github.esseckers.pursuitofwind.engine.model.Confidence
import io.github.esseckers.pursuitofwind.engine.model.Reason
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import kotlinx.datetime.LocalDate

// UI models of the Today screen: formatted for display, with no domain logic left to run in composables.

/** The answer for one day, formatted for display: times are local to the spot, wind in the rider's unit. */
internal sealed interface DayUi {
    val date: LocalDate
    val label: DayLabel

    data class Go(
        override val date: LocalDate,
        override val label: DayLabel,
        val spotId: SpotId,
        val spotName: String,
        /** Where the spot is: the destination of its route. */
        val location: GeoPoint,
        /** When the rider can ride: the window, starting later if the time to leave has passed. */
        val window: TimeRange,
        /** The day's other windows at this spot, by the clock. Most days there is none. */
        val moreWindows: List<TimeRange>,
        val wind: WindRange?,
        val kiteM2: Double?,
        val leaveBy: String,
        val leaveNow: Boolean,
        val confidence: Confidence,
        val alternatives: List<SpotChipUi>,
    ) : DayUi

    /**
     * [spots] holds every favorite spot, each shown as a chip when there are several. [rentalKites] is the rider's
     * choice to rent kites, which changes how a reason about kites reads.
     */
    data class NoGo(
        override val date: LocalDate,
        override val label: DayLabel,
        val reason: Reason,
        val rentalKites: Boolean,
        val spots: List<SpotChipUi>,
        val nextGoDay: DayLabel?,
    ) : DayUi
}

/** Mean wind across a window, rounded, in [unit]. */
internal data class WindRange(
    val low: Int,
    val high: Int,
    val unit: WindUnit,
)

/**
 * A spot a day card offers as a chip, by its name only; its forecast is one press away. On a GO day these are the other
 * spots with a window that day, on a NO-GO day every favorite spot.
 */
internal data class SpotChipUi(
    val spotId: SpotId,
    val spotName: String,
)
