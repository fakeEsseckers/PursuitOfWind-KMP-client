package io.github.esseckers.pursuitofwind.core.ui

import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.reason_dark
import io.github.esseckers.pursuitofwind.core.resources.reason_day_dark_later
import io.github.esseckers.pursuitofwind.core.resources.reason_day_dark_today
import io.github.esseckers.pursuitofwind.core.resources.reason_day_outside_riding_hours
import io.github.esseckers.pursuitofwind.core.resources.reason_overpowered_for_quiver
import io.github.esseckers.pursuitofwind.core.resources.reason_overpowered_renting
import io.github.esseckers.pursuitofwind.core.resources.reason_underpowered_for_quiver
import io.github.esseckers.pursuitofwind.core.resources.reason_underpowered_renting
import io.github.esseckers.pursuitofwind.engine.model.Reason
import kotlin.test.Test
import kotlin.test.assertEquals

class DayReasonLabelTest {
    @Test
    fun `a dark day today says it is too late`() {
        assertEquals(Res.string.reason_day_dark_today, dayReasonLabel(Reason.DARK, isToday = true, rentalKites = false))
    }

    @Test
    fun `a dark day on another date says the forecast has no daylight hours yet`() {
        assertEquals(Res.string.reason_day_dark_later, dayReasonLabel(Reason.DARK, isToday = false, rentalKites = false))
    }

    @Test
    fun `the text of an hour after dark stays`() {
        assertEquals(Res.string.reason_dark, reasonLabel(Reason.DARK, rentalKites = false))
    }

    @Test
    fun `every other reason reads the same today and on another date`() {
        Reason.entries
            .filter { it != Reason.DARK }
            .forEach { reason ->
                listOf(false, true).forEach { renting ->
                    val hourly = reasonLabel(reason, rentalKites = renting)
                    val expected = if (reason == Reason.OUTSIDE_RIDING_HOURS) Res.string.reason_day_outside_riding_hours else hourly
                    assertEquals(expected, dayReasonLabel(reason, isToday = true, rentalKites = renting), "$reason today")
                    assertEquals(expected, dayReasonLabel(reason, isToday = false, rentalKites = renting), "$reason later")
                }
            }
    }

    @Test
    fun `a rider who rents is not told that their kites are the wrong size`() {
        assertEquals(Res.string.reason_overpowered_for_quiver, reasonLabel(Reason.OVERPOWERED_FOR_QUIVER, rentalKites = false))
        assertEquals(Res.string.reason_underpowered_for_quiver, reasonLabel(Reason.UNDERPOWERED_FOR_QUIVER, rentalKites = false))
        assertEquals(Res.string.reason_overpowered_renting, reasonLabel(Reason.OVERPOWERED_FOR_QUIVER, rentalKites = true))
        assertEquals(Res.string.reason_underpowered_renting, reasonLabel(Reason.UNDERPOWERED_FOR_QUIVER, rentalKites = true))
    }

    @Test
    fun `renting changes the text of no other reason`() {
        Reason.entries
            .filterNot { it == Reason.OVERPOWERED_FOR_QUIVER || it == Reason.UNDERPOWERED_FOR_QUIVER }
            .forEach { assertEquals(reasonLabel(it, rentalKites = false), reasonLabel(it, rentalKites = true), "$it") }
    }
}
