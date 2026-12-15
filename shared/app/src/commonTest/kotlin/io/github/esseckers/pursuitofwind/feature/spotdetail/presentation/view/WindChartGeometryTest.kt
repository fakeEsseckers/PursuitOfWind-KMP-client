package io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.view

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WindChartGeometryTest {
    @Test
    fun `hours narrower than the room share it equally`() {
        assertEquals(40f, chartHourWidth(hours = 8, room = 320f, minimum = 28f))
        assertEquals(150f, chartHourWidth(hours = 2, room = 300f, minimum = 28f))
    }

    @Test
    fun `hours that fill or overfill the room keep their width`() {
        assertEquals(28f, chartHourWidth(hours = 10, room = 280f, minimum = 28f))
        assertEquals(28f, chartHourWidth(hours = 24, room = 300f, minimum = 28f))
    }

    @Test
    fun `no hours or no room do not divide by zero`() {
        assertEquals(28f, chartHourWidth(hours = 0, room = 300f, minimum = 28f))
        assertEquals(28f, chartHourWidth(hours = 8, room = 0f, minimum = 28f))
        assertEquals(28f, chartHourWidth(hours = 0, room = 0f, minimum = 28f))
    }

    @Test
    fun `a bar keeps its width at the minimum hour`() {
        val inset = barInset(hourWidth = 28f, minimum = 28f)

        assertEquals(28f * 0.18f, inset, 0.001f)
    }

    @Test
    fun `a bar grows with the hour up to a largest width and stays centered`() {
        val modest = barInset(hourWidth = 40f, minimum = 28f)
        val wide = barInset(hourWidth = 150f, minimum = 28f)

        assertEquals(40f * 0.18f, modest, 0.001f)
        // The bar is at most one and a half minimum hours wide, with the same room either side.
        assertEquals(150f - 28f * 1.5f, wide * 2, 0.001f)
        assertTrue(wide > modest)
    }
}
