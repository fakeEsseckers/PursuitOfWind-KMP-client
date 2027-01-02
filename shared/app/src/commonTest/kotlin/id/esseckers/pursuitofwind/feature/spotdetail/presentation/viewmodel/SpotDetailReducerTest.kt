package id.esseckers.pursuitofwind.feature.spotdetail.presentation.viewmodel

import id.esseckers.pursuitofwind.core.refresh.RefreshNotice
import id.esseckers.pursuitofwind.core.refresh.RefreshStatus
import id.esseckers.pursuitofwind.core.ui.DayLabel
import id.esseckers.pursuitofwind.data.model.AppError
import id.esseckers.pursuitofwind.feature.spotdetail.NORDSTRAND
import id.esseckers.pursuitofwind.feature.spotdetail.SATURDAY
import id.esseckers.pursuitofwind.feature.spotdetail.SUNDAY
import id.esseckers.pursuitofwind.feature.spotdetail.at
import id.esseckers.pursuitofwind.feature.spotdetail.forecast
import id.esseckers.pursuitofwind.feature.spotdetail.presentation.mapper.SpotDetailStateMapper
import id.esseckers.pursuitofwind.feature.spotdetail.presentation.model.Selection
import id.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailInputs
import id.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailState
import id.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailState.Content
import id.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailState.Missing
import id.esseckers.pursuitofwind.feature.spotdetail.snapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class SpotDetailReducerTest {
    private val reducer = SpotDetailReducer()
    private val now = at(SATURDAY, 8, 20)

    private val opened = SpotDetailState(SpotDetailInputs(NORDSTRAND))
    private val ready = opened.after(SpotDetailResult.DataChanged(snapshot()), SpotDetailResult.ClockTicked(now))

    private fun SpotDetailState.after(vararg results: SpotDetailResult): SpotDetailState = results.fold(this, reducer::reduce)

    @Test
    fun `the screen loads until both the data and the clock have arrived`() {
        assertEquals(Content.Loading, opened.after(SpotDetailResult.DataChanged(snapshot())).content)
        assertIs<Content.Ready>(ready.content)
    }

    @Test
    fun `a refresh is shown from its start to its end and its error stays until the next one ends`() {
        val started = ready.after(SpotDetailResult.RefreshStarted(at = now))
        val failed = started.after(SpotDetailResult.RefreshFinished(AppError.Network))
        val retrying = failed.after(SpotDetailResult.RefreshStarted(at = now + 1.minutes))
        val worked = retrying.after(SpotDetailResult.RefreshFinished(null))

        assertTrue(started.isRefreshing)
        assertEquals(RefreshStatus(finished = true, error = AppError.Network, startedAt = now), failed.inputs.refresh)
        assertEquals(RefreshNotice.OFFLINE, retrying.notice)
        assertFalse(worked.isRefreshing)
        assertEquals(null, worked.notice)
    }

    @Test
    fun `a selection shows what the whole mapping would and reuses the engine's answer`() {
        val selections = listOf(Selection.Hour(at(SATURDAY, 10)), Selection.First, Selection.Hour(at(SUNDAY, 15)))
        assertNotNull(ready.evaluation)

        for (selection in selections) {
            val selected = ready.after(SpotDetailResult.Selected(selection))
            val mapped = SpotDetailStateMapper.map(ready.inputs.copy(selection = selection))

            assertEquals(mapped.content, selected.content, selection.toString())
            assertSame(ready.evaluation, selected.evaluation)
        }
    }

    @Test
    fun `a selection after new data or a later hour shows what the whole mapping would for them`() {
        val sundayOn = snapshot(hours = forecast { local -> if (local.date == SUNDAY && local.hour in 13..16) 22.0 else 6.0 })
        val changes = listOf(SpotDetailResult.DataChanged(sundayOn), SpotDetailResult.ClockTicked(now + 6.hours))

        for (change in changes) {
            val changed = ready.after(change)
            val selected = changed.after(SpotDetailResult.Selected(Selection.First))
            val mapped = SpotDetailStateMapper.map(changed.inputs.copy(selection = Selection.First))

            assertEquals(mapped.content, selected.content, change.toString())
        }
    }

    @Test
    fun `selecting an hour changes the details and keeps the chart as it was`() {
        val before = assertIs<Content.Ready>(ready.content)
        val after = assertIs<Content.Ready>(ready.after(SpotDetailResult.Selected(Selection.Hour(at(SATURDAY, 10)))).content)

        assertEquals(at(SATURDAY, 10), after.selected.start)
        assertSame(before.chart, after.chart)
        // The map is the same picture, with the wind of the new hour over it.
        assertEquals("10:00", after.map.wind?.time)
        assertEquals(before.map, after.map.copy(wind = before.map.wind))
    }

    @Test
    fun `a spot opened for a later day starts on its first hour and keeps its day through new data`() {
        val tomorrow =
            SpotDetailState(
                SpotDetailInputs(NORDSTRAND, date = SUNDAY),
            ).after(SpotDetailResult.DataChanged(snapshot()), SpotDetailResult.ClockTicked(now))
        val content = assertIs<Content.Ready>(tomorrow.content)
        val later = assertIs<Content.Ready>(tomorrow.after(SpotDetailResult.ClockTicked(now + 1.hours)).content)

        assertEquals(
            at(SUNDAY, 0),
            content.chart.hours
                .first()
                .start,
        )
        assertEquals(DayLabel.Tomorrow, content.day)
        // An hour later it is still Sunday's whole day, and nothing on screen changed.
        assertSame(content.chart, later.chart)
    }

    @Test
    fun `the base map failing shows in the state and loading shows it again`() {
        val failed = ready.after(SpotDetailResult.BaseMapLoaded(loaded = false))
        val loaded = failed.after(SpotDetailResult.BaseMapLoaded(loaded = true))

        assertTrue(failed.baseMapFailed)
        assertFalse(loaded.baseMapFailed)
        assertSame((ready.content as Content.Ready).map, (failed.content as Content.Ready).map)
    }

    @Test
    fun `a spot deleted while its fresh forecast is shown is not found without any refresh`() {
        val gone = ready.after(SpotDetailResult.DataChanged(snapshot(spot = null)))

        assertEquals(Content.Missing(SpotDetailState.Missing.SPOT), gone.content)
        assertIs<Content.Ready>(gone.after(SpotDetailResult.DataChanged(snapshot())).content)
    }

    @Test
    fun `a spot deleted meanwhile leaves the screen and one that comes with a lookup shows`() {
        val gone = ready.after(SpotDetailResult.RefreshFinished(null), SpotDetailResult.DataChanged(snapshot(spot = null)))
        val found = gone.after(SpotDetailResult.DataChanged(snapshot()))

        assertEquals(Content.Missing(Missing.SPOT), gone.content)
        assertNull(gone.header)
        assertIs<Content.Ready>(found.content)
    }

    @Test
    fun `results that change nothing on screen keep everything as it was`() {
        val again = ready.after(SpotDetailResult.DataChanged(snapshot()))

        assertSame(ready.content, again.content)
    }

    @Test
    fun `a minute moves the line of the current time and leaves the chart as it was`() {
        val before = assertIs<Content.Ready>(ready.content)
        val after = assertIs<Content.Ready>(ready.after(SpotDetailResult.ClockTicked(now + 1.minutes)).content)

        assertSame(before.chart, after.chart)
        assertTrue(after.nowOffset!! > before.nowOffset!!)
    }

    @Test
    fun `an hour that has passed leaves the chart`() {
        val later = ready.after(SpotDetailResult.ClockTicked(now + 1.hours))
        val before = assertIs<Content.Ready>(ready.content)
        val after = assertIs<Content.Ready>(later.content)

        assertNotSame(before.chart, after.chart)
        assertEquals(before.chart.hours.size - 1, after.chart.hours.size)
        assertEquals(
            at(SATURDAY, 9),
            after.chart.hours
                .first()
                .start,
        )
    }
}
