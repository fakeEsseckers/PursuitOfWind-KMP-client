package io.github.esseckers.pursuitofwind.core.map

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.maplibre.spatialk.geojson.Position
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.seconds

/** The decision to go to the rider, on virtual time: the map and the phone are scripted flows. */
@OptIn(ExperimentalCoroutinesApi::class)
class CenterOnRiderTest {
    private val spot = Position(13.4, 52.5)
    private val moves = mutableListOf<Position>()
    private val reports = mutableListOf<Boolean>()
    private val gestures = MutableSharedFlow<Unit>()
    private val readings = MutableSharedFlow<PositionReading>()

    private suspend fun run(byRider: Boolean) =
        centerOnRider(
            readings = readings,
            gestures = gestures,
            byRider = byRider,
            moveTo = { moves += it },
            report = { reports += it },
        )

    @Test
    fun `a position within the wait gives one move and one report`() =
        runTest {
            val job = launch { run(byRider = false) }
            runCurrent()
            readings.emit(PositionReading.Fix(spot))
            job.join()

            assertEquals(listOf(spot), moves)
            assertEquals(listOf(true), reports)
        }

    @Test
    fun `no position for twelve seconds gives no move and one report of none`() =
        runTest {
            val job = launch { run(byRider = true) }
            runCurrent()
            delay(11.seconds)
            assertEquals(emptyList(), reports)
            job.join()

            assertEquals(POSITION_WAIT.inWholeMilliseconds, currentTime)
            assertEquals(emptyList(), moves)
            assertEquals(listOf(false), reports)
        }

    @Test
    fun `services turned off stop the wait at once`() =
        runTest {
            val job = launch { run(byRider = true) }
            runCurrent()
            readings.emit(PositionReading.ServicesOff)
            job.join()

            assertEquals(0, currentTime)
            assertEquals(emptyList(), moves)
            assertEquals(listOf(false), reports)
        }

    @Test
    fun `a gesture while a request of the map waits drops it`() =
        runTest {
            val job = launch { run(byRider = false) }
            runCurrent()
            gestures.emit(Unit)
            job.join()

            assertEquals(emptyList(), moves)
            assertEquals(listOf(false), reports)
        }

    @Test
    fun `a gesture does not drop the riders own tap`() =
        runTest {
            val job = launch { run(byRider = true) }
            runCurrent()
            gestures.emit(Unit)
            readings.emit(PositionReading.Fix(spot))
            job.join()

            assertEquals(listOf(spot), moves)
            assertEquals(listOf(true), reports)
        }

    @Test
    fun `a second position after the first moves nothing more and reports nothing more`() =
        runTest {
            val both =
                flow {
                    emit(PositionReading.Fix(spot))
                    emit(PositionReading.Fix(Position(1.0, 2.0)))
                }
            centerOnRider(both, gestures, byRider = false, moveTo = { moves += it }, report = { reports += it })

            assertEquals(listOf(spot), moves)
            assertEquals(listOf(true), reports)
        }
}
