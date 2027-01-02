package id.esseckers.pursuitofwind.feature.spotdetail.presentation.view

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import id.esseckers.pursuitofwind.core.designsystem.component.verdictLabel
import id.esseckers.pursuitofwind.core.resources.Res
import id.esseckers.pursuitofwind.core.resources.chart_hour
import id.esseckers.pursuitofwind.core.resources.chart_window_session
import id.esseckers.pursuitofwind.core.resources.chart_window_short
import id.esseckers.pursuitofwind.core.ui.Compass
import id.esseckers.pursuitofwind.core.ui.DayLabel
import id.esseckers.pursuitofwind.core.ui.compassWords
import id.esseckers.pursuitofwind.core.ui.dayLabel
import id.esseckers.pursuitofwind.core.ui.windUnitLabel
import id.esseckers.pursuitofwind.data.model.WindUnit
import id.esseckers.pursuitofwind.engine.model.Verdict
import id.esseckers.pursuitofwind.feature.spotdetail.presentation.model.ChartHourUi
import id.esseckers.pursuitofwind.feature.spotdetail.presentation.model.HourWindow
import org.jetbrains.compose.resources.stringResource

/**
 * The words every hour of the chart shares: the wind [unit], the names of its [days], the [compass] directions, the
 * [verdicts] and what being in a window [session] or one that is [tooShort] is called. Looked up once per chart, so an
 * hour's description takes a few string lookups, not ten.
 */
internal data class HourWords(
    val unit: String,
    val days: Map<DayLabel, String>,
    val compass: Map<Compass, String>,
    val verdicts: Map<Verdict, String>,
    val session: String,
    val tooShort: String,
)

/** [HourWords] for the hours of a chart in [unit], in the app's language; the same instance while they are equal. */
@Composable
internal fun rememberHourWords(
    hours: List<ChartHourUi>,
    unit: WindUnit,
): HourWords {
    val unitLabel = stringResource(windUnitLabel(unit))
    val days = remember(hours) { hours.map { it.day }.distinct() }.associateWith { dayLabel(it) }
    val compass = Compass.entries.associateWith { stringResource(compassWords(it)) }
    val verdicts = Verdict.entries.associateWith { stringResource(verdictLabel(it)) }
    val session = stringResource(Res.string.chart_window_session)
    val tooShort = stringResource(Res.string.chart_window_short)
    return remember(unitLabel, days, compass, verdicts, session, tooShort) {
        HourWords(unitLabel, days, compass, verdicts, session, tooShort)
    }
}

/** What a screen reader says for one hour of the chart: day, time, wind, gusts, direction, verdict and the window it is in. */
@Composable
internal fun hourDescription(
    hour: ChartHourUi,
    words: HourWords,
): String {
    val description =
        stringResource(
            Res.string.chart_hour,
            words.days.getValue(hour.day),
            hour.label,
            hour.mean,
            words.unit,
            hour.gust,
            words.compass.getValue(Compass.of(hour.bearingDeg)),
            words.verdicts.getValue(hour.verdict),
        )
    return when (hour.window) {
        HourWindow.NONE -> description
        HourWindow.SESSION -> "$description, ${words.session}"
        HourWindow.TOO_SHORT -> "$description, ${words.tooShort}"
    }
}
