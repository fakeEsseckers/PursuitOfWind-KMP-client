package io.github.esseckers.pursuitofwind.core.location

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** What a screen's ViewModel does for "my location", on a scope the test runs. */
@OptIn(ExperimentalCoroutinesApi::class)
class MyLocationDriverTest {
    private val permission = ScriptedPermission()
    private val asks = MemoryAsks()
    private var state = MyLocationState()
    private val results = mutableListOf<MyLocationResult>()

    private fun TestScope.driver(scope: CoroutineScope = backgroundScope) =
        MyLocationDriver(MyLocation(permission, asks), scope, current = { state }) { result ->
            results += result
            state = MyLocationReducer.reduce(state, result)
        }

    @Test
    fun `a tap asks and then shows the rider when they allow it`() =
        runTest {
            permission.answer = true
            val driver = driver()

            driver.handle(MyLocationIntent.Tap)
            runCurrent()

            assertEquals(listOf(MyLocationResult.Asking, MyLocationResult.Answered(granted = true)), results)
            assertEquals(MyLocationState(shown = true, centering = Centering.TAPPED), state)
        }

    @Test
    fun `a tap while the dialog is up does not ask a second time`() =
        runTest {
            permission.dialog = CompletableDeferred()
            val driver = driver()

            driver.handle(MyLocationIntent.Tap)
            runCurrent()
            driver.handle(MyLocationIntent.Tap)
            runCurrent()
            permission.dialog?.complete(true)
            runCurrent()

            assertEquals(1, permission.requests)
            assertEquals(listOf(MyLocationResult.Asking, MyLocationResult.Answered(granted = true)), results)
        }

    @Test
    fun `a screen that goes away with the dialog up does not tell the rider the position is off`() =
        runTest {
            permission.dialog = CompletableDeferred()
            val screen = CoroutineScope(StandardTestDispatcher(testScheduler) + SupervisorJob())
            val driver = driver(screen)

            driver.handle(MyLocationIntent.Tap)
            runCurrent()
            screen.cancel()
            runCurrent()

            assertEquals(listOf(MyLocationResult.Asking, MyLocationResult.Cancelled), results)
            assertEquals(MyLocationState(), state)
        }

    @Test
    fun `a map that opens runs the rule once however often the screen comes back`() =
        runTest {
            permission.answer = true
            val driver = driver()

            driver.opened()
            runCurrent()
            driver.opened()
            runCurrent()

            assertEquals(1, permission.requests)
            assertEquals(MyLocationState(shown = true, centering = Centering.OPENED, opened = true), state)
        }

    @Test
    fun `a map that opens while the dialog is up does not ask twice`() =
        runTest {
            permission.dialog = CompletableDeferred()
            val driver = driver()

            driver.opened()
            runCurrent()
            driver.opened()
            runCurrent()

            assertEquals(1, permission.requests)
        }

    @Test
    fun `the settings button opens the settings and closes the notice`() =
        runTest {
            state = MyLocationState(notice = MyLocationNotice.PERMISSION_OFF)
            val driver = driver()

            driver.handle(MyLocationIntent.OpenSettings)

            assertEquals(1, permission.settingsOpened)
            assertEquals(null, state.notice)
        }

    @Test
    fun `the map's report goes to the state`() =
        runTest {
            state = MyLocationState(shown = true, centering = Centering.TAPPED)
            val driver = driver()

            driver.handle(MyLocationIntent.Centered(found = false))

            assertEquals(MyLocationState(shown = true, notice = MyLocationNotice.NO_POSITION), state)
        }

    @Test
    fun `coming back reads the permission again and shows the rider without moving the camera`() =
        runTest {
            val driver = driver()
            driver.handle(MyLocationIntent.Tap)
            runCurrent()
            permission.allowed = true

            driver.handle(MyLocationIntent.Resumed)
            runCurrent()

            assertEquals(MyLocationResult.Rechecked(granted = true), results.last())
            assertEquals(MyLocationState(shown = true, notice = null), state)
        }

    @Test
    fun `coming back while a dialog is up reads nothing`() =
        runTest {
            permission.dialog = CompletableDeferred()
            val driver = driver()
            driver.handle(MyLocationIntent.Tap)
            runCurrent()

            driver.handle(MyLocationIntent.Resumed)
            runCurrent()

            assertEquals(listOf<MyLocationResult>(MyLocationResult.Asking), results)
        }
}
