package io.github.esseckers.pursuitofwind.core.map

import app.cash.turbine.test
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** What the zoom buttons ask of a map, and where the camera goes for each press. */
class MapZoomTest {
    private val plan = ZoomPlan()

    @Test
    fun `a press is one level in or out`() =
        runTest {
            val zoom = MapZoom()
            zoom.steps.test {
                zoom.zoomIn()
                zoom.zoomOut()
                zoom.zoomIn()

                assertEquals(MapZoom.IN, awaitItem())
                assertEquals(MapZoom.OUT, awaitItem())
                assertEquals(MapZoom.IN, awaitItem())
            }
        }

    @Test
    fun `a press nobody hears is not kept for a map that comes later`() =
        runTest {
            val zoom = MapZoom()
            zoom.zoomIn()

            zoom.steps.test { expectNoEvents() }
        }

    @Test
    fun `three quick presses in one direction are three levels from the camera`() {
        assertEquals(11.0, plan.begin(MapZoom.IN, cameraZoom = 10.0).target)
        // The camera is still at 10.2 when the next two come.
        assertEquals(12.0, plan.begin(MapZoom.IN, cameraZoom = 10.2).target)
        assertEquals(13.0, plan.begin(MapZoom.IN, cameraZoom = 10.4).target)
    }

    @Test
    fun `a press the other way steps from the camera and not from the target in flight`() {
        plan.begin(MapZoom.IN, cameraZoom = 10.0)

        assertEquals(9.5, plan.begin(MapZoom.OUT, cameraZoom = 10.5).target)
        assertEquals(8.5, plan.begin(MapZoom.OUT, cameraZoom = 10.4).target)
    }

    @Test
    fun `after a gesture or a finished move the next press steps from the camera`() {
        plan.begin(MapZoom.IN, cameraZoom = 10.0)
        plan.gesture()
        assertEquals(15.0, plan.begin(MapZoom.IN, cameraZoom = 14.0).target)

        val done = plan.begin(MapZoom.IN, cameraZoom = 14.0)
        plan.end(done)
        // The engine clamped the camera to 14.5 meanwhile.
        assertEquals(15.5, plan.begin(MapZoom.IN, cameraZoom = 14.5).target)
    }

    @Test
    fun `an earlier move that ends late does not cut the plan of a later one`() {
        val first = plan.begin(MapZoom.IN, cameraZoom = 10.0)
        val second = plan.begin(MapZoom.IN, cameraZoom = 10.3)

        plan.end(first)

        assertEquals(13.0, plan.begin(MapZoom.IN, cameraZoom = 10.6).target)
        assertEquals(12.0, second.target)
    }
}
