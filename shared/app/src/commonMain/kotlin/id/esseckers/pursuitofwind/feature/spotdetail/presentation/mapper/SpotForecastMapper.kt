package id.esseckers.pursuitofwind.feature.spotdetail.presentation.mapper

import id.esseckers.pursuitofwind.core.map.MapWindUi
import id.esseckers.pursuitofwind.core.ui.Compass
import id.esseckers.pursuitofwind.core.ui.DayLabel
import id.esseckers.pursuitofwind.core.ui.dayLabelOf
import id.esseckers.pursuitofwind.core.ui.rounded
import id.esseckers.pursuitofwind.data.model.Profile
import id.esseckers.pursuitofwind.engine.localHourLabel
import id.esseckers.pursuitofwind.engine.model.ForecastHour
import id.esseckers.pursuitofwind.engine.model.HourVerdict
import id.esseckers.pursuitofwind.engine.model.Reason
import id.esseckers.pursuitofwind.engine.model.SessionWindow
import id.esseckers.pursuitofwind.feature.spotdetail.domain.entity.SpotEvaluationEntity
import id.esseckers.pursuitofwind.feature.spotdetail.domain.mapper.SpotEvaluationMapper
import id.esseckers.pursuitofwind.feature.spotdetail.presentation.model.ChartHourUi
import id.esseckers.pursuitofwind.feature.spotdetail.presentation.model.ChartWindowUi
import id.esseckers.pursuitofwind.feature.spotdetail.presentation.model.HourDetailsUi
import id.esseckers.pursuitofwind.feature.spotdetail.presentation.model.HourWindow
import id.esseckers.pursuitofwind.feature.spotdetail.presentation.model.Selection
import id.esseckers.pursuitofwind.feature.spotdetail.presentation.model.WindChartUi
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** The time axis has a label every this many hours. */
private const val LABEL_EVERY_HOURS = 3

/**
 * Formats the engine's answer for one day at one spot ([evaluation], from `SpotEvaluationMapper`) for the chart and the
 * details of an hour. Hours and windows are shown in the spot's time zone, the day's name too: "today" is the spot's own today, as its
 * clock says, which can be another date than the rider's. [evaluation] has at least one hour.
 */
internal class SpotForecastMapper(
    private val profile: Profile,
    private val evaluation: SpotEvaluationEntity,
    private val now: Instant,
) {
    private val zone = evaluation.zone
    private val spotToday = now.toLocalDateTime(zone).date

    private val forecast: List<ForecastHour> = evaluation.hours
    private val verdicts: List<HourVerdict> = evaluation.verdicts

    /** True when no hour is left to show. */
    val isEmpty: Boolean get() = forecast.isEmpty()

    /** The day shown, named against the spot's own today. */
    val day: DayLabel get() =
        dayLabelOf(
            forecast
                .first()
                .start
                .toLocalDateTime(zone)
                .date,
            spotToday,
        )

    /** True when the day shown is today: its first hour has begun. */
    private val startsNow: Boolean get() = forecast.first().start <= now

    /**
     * How far into the first hour the current time is, from 0 to 1; null when the day is not today, so no line is
     * drawn. Apart from the chart, so a tick does not redraw it.
     */
    val nowOffset: Float? get() = if (startsNow) ((now - forecast.first().start) / 1.hours).toFloat().coerceIn(0f, 1f) else null

    fun chart(): WindChartUi {
        val highest = forecast.indices.maxOf { i -> maxOf(verdicts[i].wind.gust.metersPerSecond, forecast[i].modelRange()?.second ?: 0.0) }
        val scale = chartScale(highest, profile.windUnit)
        val windows = evaluation.windows.map { window -> ChartWindowUi(firstHourOf(window), lastHourOf(window), window.qualifies) }
        return WindChartUi(
            hours = forecast.indices.map { chartHour(it, windows) },
            windows = windows,
            grid = scale.grid,
            scaleMaxMs = scale.maxMs,
            unit = profile.windUnit,
            startsNow = startsNow,
        )
    }

    /** The index of the hour [selection] points to; the first window worth riding or the first hour when it is not on the chart. */
    fun indexOf(selection: Selection): Int =
        when (selection) {
            Selection.First -> defaultHour()
            is Selection.Hour -> forecast.indexOfFirst { it.start == selection.start }.takeIf { it >= 0 } ?: defaultHour()
        }

    fun details(index: Int): HourDetailsUi {
        val hour = forecast[index]
        val verdict = verdicts[index]
        val unit = profile.windUnit
        return HourDetailsUi(
            index = index,
            start = hour.start,
            time = localHourLabel(hour.start, zone),
            verdict = verdict.verdict,
            reason = verdict.reasons.firstOrNull(),
            rentalKites = profile.rentalKites,
            mean = verdict.wind.mean.rounded(unit),
            gust = verdict.wind.gust.rounded(unit),
            unit = unit,
            compass = Compass.of(verdict.wind.bearing.degrees),
            kiteM2 = verdict.recommendedKiteM2,
            tempC = hour.tempC.roundToInt(),
        )
    }

    /** The wind of the hour at [index], for the map above the chart. */
    fun wind(index: Int): MapWindUi {
        val wind = verdicts[index].wind
        return MapWindUi(
            from = wind.bearing,
            speed = wind.mean,
            unit = profile.windUnit,
            time = localHourLabel(forecast[index].start, zone),
        )
    }

    private fun chartHour(
        index: Int,
        windows: List<ChartWindowUi>,
    ): ChartHourUi {
        val hour = forecast[index]
        val wind = verdicts[index].wind
        val spread = hour.modelRange()
        val window = windows.firstOrNull { index in it.first..it.last }
        return ChartHourUi(
            start = hour.start,
            day = dayLabelOf(hour.start.toLocalDateTime(zone).date, spotToday),
            label = localHourLabel(hour.start, zone),
            showLabel = hour.start.toLocalDateTime(zone).hour % LABEL_EVERY_HOURS == 0,
            verdict = verdicts[index].verdict,
            window =
                when {
                    window == null -> HourWindow.NONE
                    window.qualifies -> HourWindow.SESSION
                    else -> HourWindow.TOO_SHORT
                },
            meanMs = wind.mean.metersPerSecond,
            gustMs = wind.gust.metersPerSecond,
            spreadLowMs = spread?.first,
            spreadHighMs = spread?.second,
            bearingDeg = wind.bearing.degrees,
            daylight = hour.isDaylight,
            mean = wind.mean.rounded(profile.windUnit),
            gust = wind.gust.rounded(profile.windUnit),
        )
    }

    /** The first hour of [window] on the chart: a window under way starts at the current hour. */
    private fun firstHourOf(window: SessionWindow): Int = forecast.indexOfFirst { it.start + 1.hours > window.start }.coerceAtLeast(0)

    /** The last hour of [window] on the chart. */
    private fun lastHourOf(window: SessionWindow): Int = forecast.indexOfLast { it.start < window.end }.coerceAtLeast(0)

    /**
     * The start of the first window worth riding. Without one, today's first hour (the current one); another day's first
     * hour inside the riding hours, else its first daylight hour, else its first hour, so a later day does not open at
     * midnight.
     */
    private fun defaultHour(): Int =
        SpotEvaluationMapper.firstWorthRiding(evaluation)?.let(::firstHourOf)
            ?: if (startsNow) {
                0
            } else {
                forecast.indices.firstOrNull {
                    verdicts[it].reasons.none { reason ->
                        reason == Reason.DARK ||
                            reason == Reason.OUTSIDE_RIDING_HOURS
                    }
                }
                    ?: forecast.indexOfFirst { it.isDaylight }.takeIf { it >= 0 }
                    ?: 0
            }
}

/** The lowest and highest model mean wind of the hour, in m/s; null with one model. */
private fun ForecastHour.modelRange(): Pair<Double, Double>? {
    val means = byModel.values.map { it.mean.metersPerSecond }
    return if (means.size < 2) null else means.min() to means.max()
}
