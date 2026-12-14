package io.github.esseckers.pursuitofwind.core.location

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MyLocationTest {
    private val permission = ScriptedPermission()
    private val asks = MemoryAsks()
    private val location = MyLocation(permission, asks)

    @Test
    fun `a map that opens with the position allowed asks nothing`() =
        runTest {
            permission.allowed = true

            assertEquals(MyLocationResult.Opened(granted = true), location.onOpen())

            assertEquals(0, permission.requests)
        }

    @Test
    fun `a map that opens before the rider was ever asked asks and goes to them when they allow it`() =
        runTest {
            permission.answer = true

            assertEquals(MyLocationResult.Opened(granted = true), location.onOpen())

            assertEquals(1, permission.requests)
            assertTrue(asks.asked)
        }

    @Test
    fun `a rider who refused is not asked again by the next map`() =
        runTest {
            permission.answer = false

            assertEquals(MyLocationResult.Opened(granted = false), location.onOpen())
            assertEquals(MyLocationResult.Opened(granted = false), location.onOpen())
            assertEquals(MyLocationResult.Opened(granted = false), MyLocation(permission, asks).onOpen())

            assertEquals(1, permission.requests)
        }

    @Test
    fun `a rider who was asked before is not asked when a map opens`() =
        runTest {
            asks.asked = true

            assertEquals(MyLocationResult.Opened(granted = false), location.onOpen())

            assertEquals(0, permission.requests)
        }

    @Test
    fun `a map that opens still follows a position allowed in the settings after a refusal`() =
        runTest {
            asks.asked = true
            permission.allowed = true

            assertEquals(MyLocationResult.Opened(granted = true), location.onOpen())

            assertEquals(0, permission.requests)
        }

    @Test
    fun `the button with the position allowed answers yes without asking`() =
        runTest {
            permission.allowed = true

            assertEquals(MyLocationResult.Answered(granted = true), location.onTap())

            assertEquals(0, permission.requests)
        }

    @Test
    fun `the button asks again after a refusal`() =
        runTest {
            asks.asked = true
            permission.answer = false

            assertEquals(MyLocationResult.Answered(granted = false), location.onTap())
            permission.answer = true
            assertEquals(MyLocationResult.Answered(granted = true), location.onTap())

            assertEquals(2, permission.requests)
        }

    @Test
    fun `a rider who was asked by the button is not asked again when a map opens`() =
        runTest {
            permission.answer = false

            assertEquals(MyLocationResult.Answered(granted = false), location.onTap())
            assertEquals(MyLocationResult.Opened(granted = false), location.onOpen())

            assertEquals(1, permission.requests)
        }

    @Test
    fun `the settings are the system's settings of the app`() {
        location.openSettings()

        assertEquals(1, permission.settingsOpened)
    }
}
