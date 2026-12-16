package io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model

import io.github.esseckers.pursuitofwind.core.ui.Compass
import io.github.esseckers.pursuitofwind.core.ui.DayLabel
import io.github.esseckers.pursuitofwind.data.model.WindUnit
import io.github.esseckers.pursuitofwind.engine.model.Reason
import io.github.esseckers.pursuitofwind.engine.model.Verdict
import kotlin.time.Duration
import kotlin.time.Instant

// UI models of the spot detail screen. Wind for drawing stays in m/s, so the chart's scale does not depend on the
// unit; wind for reading is rounded in the rider's unit. Times are local to the spot, departures to the rider.

/** The spot above the chart: its name and, once the rider follows it, the drive from home. */
internal data class SpotHeaderUi(
    val name: String,
    val drive: Duration?,
)

/**
 * Everything the wind chart draws, one entry per hour of one day at the spot.
 *
 * @property startsNow true when the first hour is the current one (today), where the time axis says "Now".
 * @property scaleMaxMs the wind speed at the top of the chart.
 * @property grid the horizontal lines, from the bottom up.
 */
internal data class WindChartUi(
    val hours: List<ChartHourUi>,
    val windows: List<ChartWindowUi>,
    val grid: List<GridLineUi>,
    val scaleMaxMs: Double,
    val unit: WindUnit,
    val startsNow: Boolean,
)

/**
 * One hour on the chart.
 *
 * @property day the day of the hour as the rider names it: today, tomorrow or a weekday.
 * @property label the local time, such as `14:00`; both hours of a clock change carry their offset.
 * @property showLabel true every third hour, where the time axis has a label.
 * @property window whether the hour is in a session window, which the chart highlights.
 * @property spreadLowMs the lowest weather model's mean wind; null when only one model is available.
 * @property spreadHighMs the highest weather model's mean wind; null when only one model is available.
 * @property bearingDeg where the wind comes from, in degrees.
 */
internal data class ChartHourUi(
    val start: Instant,
    val day: DayLabel,
    val label: String,
    val showLabel: Boolean,
    val verdict: Verdict,
    val window: HourWindow,
    val meanMs: Double,
    val gustMs: Double,
    val spreadLowMs: Double?,
    val spreadHighMs: Double?,
    val bearingDeg: Double,
    val daylight: Boolean,
    val mean: Int,
    val gust: Int,
)

/** Whether an hour is part of a session window, and of what kind. */
internal enum class HourWindow {
    NONE,

    /** A window worth riding: it is long enough for the rider after the drive. */
    SESSION,

    /** A window too short for the rider after the drive. */
    TOO_SHORT,
}

/** A session window on the chart, from hour [first] to hour [last] inclusive; [qualifies] is false when too short. */
internal data class ChartWindowUi(
    val first: Int,
    val last: Int,
    val qualifies: Boolean,
)

/** A horizontal line of the chart at [ms], labeled [value] in the chart's unit. */
internal data class GridLineUi(
    val ms: Double,
    val value: Int,
)

/**
 * The hour the rider tapped, in words: the line under the chart.
 *
 * @property index the hour's index on the chart.
 * @property reason why it is not a GO, the most severe reason; null for GO.
 * @property rentalKites the rider rents kites, which changes how a reason about kites reads.
 */
internal data class HourDetailsUi(
    val index: Int,
    val start: Instant,
    val time: String,
    val verdict: Verdict,
    val reason: Reason?,
    val rentalKites: Boolean,
    val mean: Int,
    val gust: Int,
    val unit: WindUnit,
    val compass: Compass,
    val kiteM2: Double?,
    val tempC: Int,
)
