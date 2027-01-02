package id.esseckers.pursuitofwind.core.map

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.unit.Density
import id.esseckers.pursuitofwind.data.model.WindUnit
import id.esseckers.pursuitofwind.engine.model.Bearing
import id.esseckers.pursuitofwind.engine.model.WindSpeed
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestCoroutineScheduler
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.jetbrains.skia.Bitmap
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class WindStreamsTest {
    /** The phone's setting: 0 while its animations are off. */
    private class Animations(
        on: Boolean,
    ) : MotionDurationScale {
        override var scaleFactor by mutableFloatStateOf(if (on) 1f else 0f)
    }

    private val scenes = mutableListOf<ImageComposeScene>()

    @AfterTest
    fun close() = scenes.forEach { it.close() }

    private fun wind(
        from: Double,
        knots: Double = 20.0,
    ) = MapWindUi(from = Bearing(from), speed = WindSpeed.knots(knots), unit = WindUnit.KNOTS)

    /** Streams on screen, and the wind they show, which can change. */
    private inner class Streams(
        wind: MapWindUi,
        animations: Animations = Animations(on = true),
    ) {
        var wind by mutableStateOf(wind)
        private var now = 0
        private val scheduler = TestCoroutineScheduler()
        private val scene =
            ImageComposeScene(WIDTH, HEIGHT, Density(1f), coroutineContext = UnconfinedTestDispatcher(scheduler) + animations) {
                WindStreams(wind = this.wind, onDark = false, modifier = Modifier.fillMaxSize())
            }.also { scenes += it }

        /** How opaque each dot of the next frame is, in rows from the top, [afterMs] after the one before it. */
        fun picture(afterMs: Int = 0): List<List<Int>> {
            now += afterMs
            scheduler.advanceTimeBy(afterMs.milliseconds)
            val dots = Bitmap.makeFromImage(scene.render(now * NANOS_IN_MILLI))
            return List(HEIGHT) { y -> List(WIDTH) { x -> dots.getColor(x, y) ushr ALPHA_SHIFT } }
        }

        /** The last of [count] frames that come one by one, as on a phone. */
        fun pictureAfter(count: Int): List<List<Int>> = List(count) { picture(FRAME_MS) }.last()
    }

    @Test
    fun `the streams run while they are on screen`() {
        val streams = Streams(wind(from = 270.0))
        val first = streams.picture()

        assertTrue(first.any { row -> row.any { it > 0 } }, "The first picture has streams already")
        assertNotEquals(first, streams.pictureAfter(count = 12))
    }

    @Test
    fun `about every second frame of a phone moves the streams`() {
        val streams = Streams(wind(from = 270.0))
        val pictures = List(60) { streams.picture(FRAME_MS) }

        assertTrue(pictures.zipWithNext().count { (before, after) -> before != after } in 25..32)
    }

    @Test
    fun `with the phone's animations off the streams stand still and still show until they are on again`() {
        val animations = Animations(on = false)
        val streams = Streams(wind(from = 270.0), animations)
        val first = streams.picture()

        assertTrue(first.any { row -> row.any { it > 0 } })
        assertEquals(first, streams.pictureAfter(count = 60))

        animations.scaleFactor = 1f
        assertNotEquals(first, streams.pictureAfter(count = 12))
    }

    @Test
    fun `a stream is densest at its head which points where the wind blows to`() {
        // A west wind blows to the right: along a row the streams get denser dot by dot and end at once.
        assertTrue(growth(Streams(wind(from = 270.0)).picture()) > 0, "west")
        assertTrue(growth(Streams(wind(from = 90.0)).picture()) < 0, "east")
        assertTrue(growth(columns(Streams(wind(from = 0.0)).picture())) > 0, "north")
        assertTrue(growth(columns(Streams(wind(from = 180.0)).picture())) < 0, "south")
    }

    @Test
    fun `another wind turns the streams on screen to itself`() {
        val streams = Streams(wind(from = 270.0))
        streams.picture()
        streams.wind = wind(from = 180.0)

        assertTrue(growth(columns(streams.pictureAfter(count = 120))) < 0)
    }

    @Test
    fun `the stronger the wind the longer and the faster the streams`() {
        // The first picture has the same streams at the same moments of their runs in any wind.
        val dots =
            listOf(8.0, 16.0, 24.0).map { knots ->
                Streams(wind(from = 270.0, knots = knots)).picture().sumOf { row ->
                    row.count {
                        it >
                            0
                    }
                }
            }

        assertTrue(dots[0] < dots[1] && dots[1] < dots[2], "$dots")
        assertTrue(runsPerSecond(speedMs = 4f) < runsPerSecond(speedMs = 8f))
    }

    /** How many more dots are a little denser than the one before them than a little paler. */
    private fun growth(rows: List<List<Int>>): Int =
        rows.sumOf { row ->
            row.zipWithNext().sumOf { (before, after) ->
                when (after - before) {
                    in 1..SMALL_STEP -> 1
                    in -SMALL_STEP..-1 -> -1
                    else -> 0
                }
            }
        }

    private fun columns(rows: List<List<Int>>): List<List<Int>> = rows.first().indices.map { x -> rows.map { it[x] } }

    @Test
    fun `the direction turns the shorter way round`() {
        assertEquals(20f, shorterTurn(from = 350f, to = 10f), absoluteTolerance = 0.001f)
        assertEquals(-20f, shorterTurn(from = 10f, to = 350f), absoluteTolerance = 0.001f)
        assertEquals(90f, shorterTurn(from = 180f, to = 270f), absoluteTolerance = 0.001f)
        assertEquals(0f, shorterTurn(from = 370f, to = 10f), absoluteTolerance = 0.001f)
        // The direction shown keeps counting past a full turn, either way.
        assertEquals(20f, shorterTurn(from = 710f, to = 10f), absoluteTolerance = 0.001f)
        assertEquals(-20f, shorterTurn(from = -350f, to = 350f), absoluteTolerance = 0.001f)
    }

    private companion object {
        const val WIDTH = 360
        const val HEIGHT = 200
        const val ALPHA_SHIFT = 24
        const val NANOS_IN_MILLI = 1_000_000L

        /** A phone that draws 60 frames a second. */
        const val FRAME_MS = 16

        /** A stream's tail grows by less than this from dot to dot; its edges and its head by more. */
        const val SMALL_STEP = 12
    }
}
