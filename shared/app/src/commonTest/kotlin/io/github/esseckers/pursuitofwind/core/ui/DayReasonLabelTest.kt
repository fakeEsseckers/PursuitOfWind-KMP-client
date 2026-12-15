package io.github.esseckers.pursuitofwind.core.ui

import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.reason_dark
import io.github.esseckers.pursuitofwind.core.resources.reason_day_dark_later
import io.github.esseckers.pursuitofwind.core.resources.reason_day_dark_today
import io.github.esseckers.pursuitofwind.core.resources.reason_day_outside_riding_hours
import io.github.esseckers.pursuitofwind.engine.model.Reason
import kotlin.test.Test
import kotlin.test.assertEquals

class DayReasonLabelTest {
    @Test
    fun `a dark day today says it is too late`() {
        assertEquals(Res.string.reason_day_dark_today, dayReasonLabel(Reason.DARK, isToday = true))
    }

    @Test
    fun `a dark day on another date says the forecast has no daylight hours yet`() {
        assertEquals(Res.string.reason_day_dark_later, dayReasonLabel(Reason.DARK, isToday = false))
    }

    @Test
    fun `the text of an hour after dark stays`() {
        assertEquals(Res.string.reason_dark, reasonLabel(Reason.DARK))
    }

    @Test
    fun `every other reason reads the same today and on another date`() {
        Reason.entries
            .filter { it != Reason.DARK }
            .forEach { reason ->
                val expected =
                    if (reason == Reason.OUTSIDE_RIDING_HOURS) Res.string.reason_day_outside_riding_hours else reasonLabel(reason)
                assertEquals(expected, dayReasonLabel(reason, isToday = true), "$reason today")
                assertEquals(expected, dayReasonLabel(reason, isToday = false), "$reason later")
            }
    }
}
