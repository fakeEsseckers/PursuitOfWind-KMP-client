package io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.view

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Sizes
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Spacing
import io.github.esseckers.pursuitofwind.core.designsystem.theme.WindChartColors
import io.github.esseckers.pursuitofwind.core.designsystem.theme.windChartColors
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.chart_now
import io.github.esseckers.pursuitofwind.core.resources.chart_show_details
import io.github.esseckers.pursuitofwind.core.ui.windUnitLabel
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.ChartHourUi
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.WindChartUi
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

/**
 * The hourly wind chart, drawn on a canvas: a bar of mean wind per hour in the color of its verdict, gust ticks, the
 * weather models' range as a band, direction arrows, windows and night as tinted backgrounds, and the time in the
 * spot's zone. It scrolls sideways when the day does not fit; the wind scale on the left stays. A day with so few hours
 * that they would stand in part of the width shares it equally instead (see [chartHourWidth]), and then it does not scroll. Time runs left
 * to right in every language.
 *
 * The chart shows one day. A session window (a stretch worth the drive) is highlighted: a tint in the GO color and a
 * stripe along the top of the bars, muted for one too short for the rider. The drawing is for the eye only. On top of it
 * lies one invisible cell per hour that screen readers read as text ("Saturday 14:00: 18 kn, gusts 24 kn, …, in your
 * session") and that takes taps, so every hour can be reached without seeing the chart. The cells are 28 dp wide, under
 * Android's 48 dp guideline but above WCAG's 24 px minimum: a day at 48 dp would show a quarter of it per screen.
 *
 * The [selected] hour is framed and scrolled into view when it is not in view already. The line at the current time is a
 * layer of its own, [nowOffset] into the first hour, so the minute ticking does not redraw the chart; without it (the day
 * is not today) there is no line.
 */
@Composable
internal fun WindChart(
    chart: WindChartUi,
    selected: Int,
    nowOffset: Float?,
    onSelectHour: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val labelStyle = MaterialTheme.typography.labelSmall
    val layout = rememberChartLayout(labelStyle)
    val colors = windChartColors()
    val hourPx = with(LocalDensity.current) { Sizes.chartHour.toPx() }
    // The window's width stands in for the chart's until the chart is measured, so the first frame already shows the
    // selected hour (a spot opened for tomorrow does not start at today and jump). It is read once and not followed:
    // after the first frame the effect below scrolls. A window of unknown width leaves that to the effect too.
    val windowInfo = LocalWindowInfo.current
    val initial =
        remember {
            val window = Snapshot.withoutReadObservation { windowInfo.containerSize.width }
            if (window > 0) scrollTarget(selected, hourPx, viewport = window, current = 0) ?: 0 else 0
        }
    val scroll = rememberScrollState(initial = initial)
    // Written when the chart is measured and read only by the effect, so measuring it does not compose it again.
    val viewport = remember { mutableIntStateOf(0) }
    val placed = remember { mutableStateOf(false) }
    LaunchedEffect(selected, hourPx) {
        snapshotFlow { viewport.intValue }.filter { it > 0 }.collectLatest { width ->
            val target = scrollTarget(selected, hourPx, width, scroll.value)
            // The first placement jumps; later ones, when the chosen hour changes, glide.
            if (target != null) {
                if (placed.value) scroll.animateScrollTo(target) else scroll.scrollTo(target)
            }
            placed.value = true
        }
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Row(modifier = modifier.fillMaxWidth().testTag("spot.chart")) {
            WindScale(chart, layout, colors, labelStyle)
            // The room is known from the constraints before the first draw, so the hours never jump from 28 dp to the
            // stretched width. The scroll sits inside, where the content may be as wide as it likes.
            BoxWithConstraints(modifier = Modifier.weight(1f).onSizeChanged { viewport.intValue = it.width }) {
                val room = constraints.maxWidth.toFloat()
                val hours = chart.hours.size
                val stretched = hours * hourPx < room
                // One width of an hour for everything below: bars, tints, the line, the frame, the labels and the cells.
                val hourWidth = chartHourWidth(hours, room, hourPx)
                val contentWidth = with(LocalDensity.current) { (if (stretched) room else hours * hourPx).toDp() }
                Box(modifier = Modifier.horizontalScroll(scroll)) {
                    val size = Modifier.size(contentWidth, layout.total)
                    ChartCanvas(chart, layout, colors, labelStyle, size, hourWidth, hourPx)
                    if (nowOffset != null) NowLine(nowOffset, layout, colors, size, hourWidth)
                    SelectionFrame(selected, layout, colors, hourWidth)
                    Row(modifier = size.selectableGroup()) {
                        val label = stringResource(Res.string.chart_show_details)
                        val words = rememberHourWords(chart.hours, chart.unit)
                        chart.hours.forEachIndexed { i, hour ->
                            // Stretched, the slots share the room by weight, so the last one ends at the edge to the pixel.
                            val cell = if (stretched) Modifier.weight(1f) else Modifier.width(Sizes.chartHour)
                            HourCell(i, hour, words, cell, isSelected = i == selected, onClickLabel = label, onClick = { onSelectHour(i) })
                        }
                    }
                }
            }
        }
    }
}

/**
 * Where to scroll so the [selected] hour shows a third of the way into a [viewport] scrolled to [current]; null while it
 * is in view already.
 */
private fun scrollTarget(
    selected: Int,
    hourPx: Float,
    viewport: Int,
    current: Int,
): Int? {
    val left = selected * hourPx
    if (left >= current && left + hourPx <= current + viewport) return null
    return (left - viewport / VIEWPORT_LEAD).roundToInt().coerceAtLeast(0)
}

@Composable
internal fun rememberChartLayout(labelStyle: TextStyle): ChartLayout {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // Lanes with text grow with the font size, so labels are never cut at 200%. Measured once per style and density,
    // not on every tick or selection.
    return remember(measurer, labelStyle, density) {
        val textHeight =
            with(density) {
                measurer
                    .measure("00:00", labelStyle)
                    .size.height
                    .toDp()
            }
        val textLane = textHeight + Spacing.xs * 2
        ChartLayout(top = Spacing.xs, plot = Sizes.chartPlot, arrowLane = Sizes.chartArrowLane, timeLane = textLane)
    }
}

/**
 * Everything but the current time and the selection. Built once per chart, size and theme, then only drawn, in a layer
 * of its own: a ripple on an hour, a new selection or the line at the current time do not record it again.
 */
@Composable
private fun ChartCanvas(
    chart: WindChartUi,
    layout: ChartLayout,
    colors: WindChartColors,
    labelStyle: TextStyle,
    modifier: Modifier,
    hourWidth: Float,
    minimumHourWidth: Float,
) {
    val measurer = rememberTextMeasurer()
    val now = stringResource(Res.string.chart_now)
    Spacer(
        modifier =
            modifier.graphicsLayer().drawWithCache {
                val plotTop = layout.top.toPx()
                val plotBottom = plotTop + layout.plot.toPx()
                val geometry =
                    ChartGeometry(
                        chart = chart,
                        hourWidth = hourWidth,
                        plotTop = plotTop,
                        plotBottom = plotBottom,
                        arrowBottom = plotBottom + layout.arrowLane.toPx(),
                        barInset = barInset(hourWidth, minimumHourWidth),
                    )
                val padding = Spacing.xs.toPx()
                val times =
                    chart.hours.indices
                        .filter { it == 0 || chart.hours[it].showLabel }
                        .map { i -> i to measurer.measure(if (i == 0 && chart.startsNow) now else chart.hours[i].label, labelStyle) }
                val text =
                    ChartText(
                        times = withoutOverlaps(times, geometry, gap = padding),
                        padding = padding,
                    )
                val line = Sizes.border.toPx() * LINE_STROKE
                val strokes =
                    ChartStrokes(
                        hairline = Sizes.border.toPx(),
                        line = line,
                        bold = Sizes.border.toPx() * BOLD_STROKE,
                        corner = Sizes.border.toPx() * CORNER,
                        arrow = arrowPath(layout.arrowLane.toPx() * ARROW_LENGTH),
                        windowEdge = Sizes.border.toPx() * WINDOW_EDGE,
                    )
                onDrawBehind { drawChart(geometry, colors, text, strokes) }
            },
    )
}

/** A dashed line at the current time, across the bars. */
@Composable
private fun NowLine(
    nowOffset: Float,
    layout: ChartLayout,
    colors: WindChartColors,
    modifier: Modifier,
    hourWidth: Float,
) {
    Spacer(
        modifier =
            modifier.drawWithCache {
                val dash = Sizes.border.toPx() * BOLD_STROKE * DASH
                val effect = PathEffect.dashPathEffect(floatArrayOf(dash, dash))
                val x = nowOffset * hourWidth
                val top = layout.top.toPx()
                val bottom = top + layout.plot.toPx()
                val width = Sizes.border.toPx() * LINE_STROKE
                onDrawBehind { drawLine(colors.now, Offset(x, top), Offset(x, bottom), strokeWidth = width, pathEffect = effect) }
            },
    )
}

/** The wind values of the grid lines, next to the chart, and the unit on the row of the times. */
@Composable
private fun WindScale(
    chart: WindChartUi,
    layout: ChartLayout,
    colors: WindChartColors,
    labelStyle: TextStyle,
) {
    val measurer = rememberTextMeasurer()
    val unit = stringResource(windUnitLabel(chart.unit))
    val widest = (chart.grid.map { it.value.toString() } + unit).maxOf { measurer.measure(it, labelStyle).size.width }
    val width = with(LocalDensity.current) { widest.toDp() } + Spacing.s
    Spacer(
        modifier =
            Modifier.width(width).height(layout.total).drawWithCache {
                val plotTop = layout.top.toPx()
                val plotHeight = layout.plot.toPx()
                val timesTop = plotTop + plotHeight + layout.arrowLane.toPx()
                val padding = Spacing.xs.toPx()
                val unitText = measurer.measure(unit, labelStyle)
                val labels =
                    chart.grid.map { line ->
                        val y = plotTop + plotHeight * (1 - (line.ms / chart.scaleMaxMs).toFloat().coerceIn(0f, 1f))
                        y to measurer.measure(line.value.toString(), labelStyle)
                    }
                onDrawBehind {
                    drawText(
                        unitText,
                        color = colors.text,
                        topLeft = Offset(size.width - unitText.size.width - padding, timesTop + padding),
                    )
                    labels.forEach { (y, label) ->
                        drawText(
                            label,
                            color = colors.text,
                            topLeft =
                                Offset(
                                    size.width - label.size.width - padding,
                                    y - label.size.height / 2f,
                                ),
                        )
                    }
                }
            },
    )
}

/** A frame around the selected hour, from the top of the bars to the arrows. */
@Composable
private fun SelectionFrame(
    selected: Int,
    layout: ChartLayout,
    colors: WindChartColors,
    hourWidth: Float,
) {
    val density = LocalDensity.current
    Box(
        modifier =
            Modifier
                .offset { IntOffset((hourWidth * selected).roundToInt(), layout.top.roundToPx()) }
                .size(with(density) { hourWidth.toDp() }, layout.plot + layout.arrowLane)
                .border(Sizes.border * SELECTION_STROKE, colors.selection, MaterialTheme.shapes.extraSmall)
                .testTag("spot.chart.selection"),
    )
}

/**
 * One invisible, tappable hour, read by screen readers. A composable of its own, so a new selection recomposes the two
 * cells whose state changed, not all 72.
 */
@Composable
private fun HourCell(
    index: Int,
    hour: ChartHourUi,
    words: HourWords,
    modifier: Modifier,
    isSelected: Boolean,
    onClickLabel: String,
    onClick: () -> Unit,
) {
    val description = hourDescription(hour, words)
    Box(
        modifier =
            modifier
                .fillMaxHeight()
                .clickable(onClickLabel = onClickLabel, role = Role.Tab, onClick = onClick)
                .semantics {
                    contentDescription = description
                    selected = isSelected
                }.testTag("spot.hour.$index"),
    )
}

/** How far into the view a hour scrolled into view lands: a third of the way, so the hours after it show too. */
private const val VIEWPORT_LEAD = 3f
private const val WINDOW_EDGE = 4f
private const val LINE_STROKE = 1.5f
private const val BOLD_STROKE = 2.5f
private const val CORNER = 2f
private const val ARROW_LENGTH = 0.6f
private const val DASH = 1.5f
private const val SELECTION_STROKE = 2
