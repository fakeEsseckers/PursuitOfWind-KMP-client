package id.esseckers.pursuitofwind.core.map

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DoubleState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.dp
import id.esseckers.pursuitofwind.core.designsystem.theme.DarkColors
import id.esseckers.pursuitofwind.core.designsystem.theme.LightColors
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.time.Duration.Companion.milliseconds

/**
 * The wind over a picture of a place, as streams that run the way it blows: the stronger it is, the faster and the longer
 * they are. Another [wind] turns them to itself the shorter way round. A stream fades towards its tail, so it shows the
 * direction standing still too, as it does while the phone's animations are off. North is up: for a map that does not
 * rotate, [onDark] or light. Decorative: [WindLabel] says the same in words.
 */
@Composable
internal fun WindStreams(
    wind: MapWindUi,
    onDark: Boolean,
    modifier: Modifier = Modifier,
) {
    val from = turningTo(wind.from.degrees.toFloat())
    val speed =
        animateFloatAsState(
            wind.speed.metersPerSecond
                .toFloat()
                .coerceAtMost(FASTEST_MS),
            label = "wind speed",
        )
    val runs = runsAt(speed)
    val color = (if (onDark) DarkColors else LightColors).primary
    // The states are read in the draw phase, so a frame draws and composes nothing.
    Canvas(modifier = modifier.clipToBounds()) { streams(runs.value, from.value, speed.value, color) }
}

/** The direction on its way to [degrees], the shorter way round: from 350° to 10° it turns by 20°, through north. */
@Composable
private fun turningTo(degrees: Float): State<Float> {
    val shown = remember { Animatable(degrees) }
    LaunchedEffect(degrees) { shown.animateTo(shown.value + shorterTurn(shown.value, degrees)) }
    return shown.asState()
}

/** The turn from one direction to another, from -180° to 180°, clockwise when positive. */
internal fun shorterTurn(
    from: Float,
    to: Float,
): Float {
    val turn = (to - from) % FULL_TURN_DEG
    return when {
        turn > HALF_TURN_DEG -> turn - FULL_TURN_DEG
        turn < -HALF_TURN_DEG -> turn + FULL_TURN_DEG
        else -> turn
    }
}

/**
 * How many runs a stream has made so far in the wind of [speed], in m/s: it grows while the streams are on screen, and
 * not at all while the phone's animations are off. A change of the speed changes its pace, not where the streams are.
 */
@Composable
private fun runsAt(speed: State<Float>): DoubleState {
    val current by speed
    val runs = remember { mutableDoubleStateOf(0.0) }
    LaunchedEffect(Unit) {
        val motion = currentCoroutineContext()[MotionDurationScale]
        var drawnAt: Long? = null
        while (true) {
            if (motion?.scaleFactor == 0f) {
                snapshotFlow { motion.scaleFactor }.first { it > 0f }
                drawnAt = null
            }
            withInfiniteAnimationFrameNanos { now ->
                // After a pause, such as the app in the background, the streams go on from where they were.
                val passed = (drawnAt?.let { now - it } ?: 0L).coerceAtMost(LONGEST_FRAME_NANOS)
                runs.doubleValue += passed / NANOS_IN_SECOND * runsPerSecond(current)
                drawnAt = now
            }
            // Thin slow streams look the same at half the frames. The next one is asked for only after the pause: a phone
            // draws for as long as anyone waits for a frame, whether the frame changes the picture or not.
            delay(FRAME_PAUSE)
        }
    }
    return runs
}

internal fun runsPerSecond(speedMs: Float): Double = SLOWEST_RUNS + speedMs * RUNS_PER_MS

/**
 * The streams after [runs] runs, in a wind [from] these degrees. Every stream appears, runs and fades out again, each at
 * its own moment, and starts the next run at another place. The places follow a sequence that fills the picture evenly
 * without a visible pattern, and need no memory: the same [runs] draw the same picture.
 */
private fun DrawScope.streams(
    runs: Double,
    from: Float,
    speedMs: Float,
    color: Color,
) {
    val count = (size.width.toDp().value * size.height.toDp().value / AREA_PER_STREAM).roundToInt().coerceIn(FEWEST, MOST)
    val run = (SHORTEST_RUN + RUN_PER_MS * speedMs).toPx()
    val tail = (SHORTEST_TAIL + TAIL_PER_MS * speedMs).toPx()
    val sway = SWAY.toPx()
    val width = STREAM_WIDTH.toPx()
    val fading = Brush.linearGradient(listOf(color.copy(alpha = 0f), color), start = Offset(-tail, 0f), end = Offset.Zero)
    repeat(count) { stream ->
        val made = runs + spread(stream.toDouble(), MOMENT_STEP)
        val before = floor(made)
        val done = (made - before).toFloat()
        val place = stream + before * count
        val x = spread(place, PLACE_STEP_X).toFloat() * size.width
        val y = spread(place, PLACE_STEP_Y).toFloat() * size.height
        withTransform({
            translate(x, y)
            // The wind comes from there and blows the other way; on the canvas 0° is to the right, not up.
            rotate(from + QUARTER_TURN_DEG, pivot = Offset.Zero)
            translate(left = (done - HALF) * run, top = sin(done * PI.toFloat() + stream) * sway)
        }) {
            drawLine(
                brush = fading,
                start = Offset(-tail, 0f),
                end = Offset.Zero,
                strokeWidth = width,
                cap = StrokeCap.Round,
                alpha = STREAM_OPACITY * sin(done * PI.toFloat()),
            )
        }
    }
}

/** The [index]th number of an additive sequence from 0 to 1 whose neighbours are [step] apart. */
private fun spread(
    index: Double,
    step: Double,
): Double = (index * step).let { it - floor(it) }

private const val FULL_TURN_DEG = 360f
private const val HALF_TURN_DEG = 180f
private const val QUARTER_TURN_DEG = 90f
private const val HALF = 0.5f

/** A storm looks no faster than this, about 45 kn: no one rides in it, and faster streams only flicker. */
private const val FASTEST_MS = 23f

/** Until every second frame of the 60 a second a phone draws: about 30 a second. */
private val FRAME_PAUSE = 28.milliseconds
private const val LONGEST_FRAME_NANOS = 100_000_000L
private const val NANOS_IN_SECOND = 1_000_000_000.0

/** Runs a stream makes in a second in no wind, and how many more for each m/s. */
private const val SLOWEST_RUNS = 0.12
private const val RUNS_PER_MS = 0.054

private val SHORTEST_RUN = 26.dp
private val RUN_PER_MS = 3.7.dp
private val SHORTEST_TAIL = 13.dp
private val TAIL_PER_MS = 2.3.dp
private val SWAY = 3.dp
private val STREAM_WIDTH = 2.5.dp
private const val STREAM_OPACITY = 0.85f

/** One stream for this many square dp: about 25 on the map of a spot's screen, 15 on a card. */
private const val AREA_PER_STREAM = 2_800f
private const val FEWEST = 8
private const val MOST = 60

// The steps of evenly spread sequences: the golden ratio for one dimension, and its counterparts for two.
private const val MOMENT_STEP = 0.6180339887498949
private const val PLACE_STEP_X = 0.7548776662466927
private const val PLACE_STEP_Y = 0.5698402909980532
