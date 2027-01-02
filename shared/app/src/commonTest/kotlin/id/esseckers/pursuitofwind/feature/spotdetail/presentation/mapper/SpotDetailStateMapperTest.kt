package id.esseckers.pursuitofwind.feature.spotdetail.presentation.mapper

import id.esseckers.pursuitofwind.core.map.MapWindUi
import id.esseckers.pursuitofwind.core.refresh.RefreshNotice
import id.esseckers.pursuitofwind.core.refresh.RefreshStatus
import id.esseckers.pursuitofwind.core.resources.Res
import id.esseckers.pursuitofwind.core.resources.error_network
import id.esseckers.pursuitofwind.core.resources.spot_no_forecast
import id.esseckers.pursuitofwind.core.ui.DayLabel
import id.esseckers.pursuitofwind.data.model.AppError
import id.esseckers.pursuitofwind.data.model.WindUnit
import id.esseckers.pursuitofwind.engine.model.Bearing
import id.esseckers.pursuitofwind.engine.model.WindSpeed
import id.esseckers.pursuitofwind.feature.spotdetail.NORDSTRAND
import id.esseckers.pursuitofwind.feature.spotdetail.SATURDAY
import id.esseckers.pursuitofwind.feature.spotdetail.SUNDAY
import id.esseckers.pursuitofwind.feature.spotdetail.at
import id.esseckers.pursuitofwind.feature.spotdetail.domain.entity.SpotDetailSnapshotEntity
import id.esseckers.pursuitofwind.feature.spotdetail.nordstrand
import id.esseckers.pursuitofwind.feature.spotdetail.presentation.model.Selection
import id.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailInputs
import id.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailState.Content
import id.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailState.Missing
import id.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotHeaderUi
import id.esseckers.pursuitofwind.feature.spotdetail.snapshot
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class SpotDetailStateMapperTest {
    private val now = at(SATURDAY, 8, 20)
    private val fetched = now - 25.minutes
    private val done = RefreshStatus(finished = true, startedAt = fetched)

    private fun state(
        snapshot: SpotDetailSnapshotEntity? = snapshot(fetched),
        refresh: RefreshStatus = done,
        now: Instant? = this.now,
        adjust: (SpotDetailInputs) -> SpotDetailInputs = { it },
    ) = SpotDetailStateMapper.map(adjust(SpotDetailInputs(NORDSTRAND, snapshot = snapshot, now = now, refresh = refresh)))

    @Test
    fun `the screen loads until the data and the clock arrive`() {
        assertEquals(Content.Loading, state(snapshot = null).content)
        assertEquals(Content.Loading, state(now = null).content)
        assertTrue(state(snapshot = null, refresh = RefreshStatus(refreshing = true)).isRefreshing)
    }

    @Test
    fun `the forecast shows with the spot and how old it is`() {
        val ready = state()

        val content = assertIs<Content.Ready>(ready.content)
        assertEquals(SpotHeaderUi("Nordstrand Bay", 2.hours), ready.header)
        assertEquals(25.minutes, ready.updatedAgo)
        assertNull(ready.notice)
        assertEquals(content.chart.hours.indexOfFirst { it.start == at(SATURDAY, 13) }, content.selected.index)
        assertEquals(DayLabel.Today, content.day)
    }

    @Test
    fun `the screen shows the day it was opened for and today without one`() {
        val tomorrow = assertIs<Content.Ready>(state { it.copy(date = SUNDAY) }.content)
        val today = assertIs<Content.Ready>(state().content)

        assertEquals(DayLabel.Tomorrow, tomorrow.day)
        assertEquals(DayLabel.Today, today.day)
        assertEquals(
            at(SUNDAY, 0),
            tomorrow.chart.hours
                .first()
                .start,
        )
        // No window on Sunday: not midnight, the first hour inside the riding hours.
        assertTrue(tomorrow.selected.index > 0)
        assertNull(tomorrow.nowOffset)
    }

    @Test
    fun `a past day or one the forecast does not cover shows today`() {
        val past = assertIs<Content.Ready>(state { it.copy(date = LocalDate(2026, 10, 20)) }.content)
        val beyond = assertIs<Content.Ready>(state { it.copy(date = LocalDate(2026, 11, 20)) }.content)

        assertEquals(
            at(SATURDAY, 8),
            past.chart.hours
                .first()
                .start,
        )
        assertEquals(past.chart, beyond.chart)
    }

    @Test
    fun `the map preview shows the pin of the spot with its water`() {
        val ready = assertIs<Content.Ready>(state().content)
        val spot = nordstrand()

        assertTrue(ready.map.preview)
        assertEquals(spot.location, ready.map.pin)
        assertEquals(spot.water, ready.map.water)
        assertEquals(spot.location, ready.map.start.center)
        assertEquals(emptyList(), ready.map.markers)
    }

    @Test
    fun `a spot is judged with the drive to it`() {
        // At 13:00 the window is too short after a drive of two hours, but worth riding after one.
        val late = at(SATURDAY, 13)
        val far = assertIs<Content.Ready>(state(now = late).content)
        val near = assertIs<Content.Ready>(state(snapshot(fetched, spot = nordstrand().copy(drive = 1.hours)), now = late).content)

        assertFalse(
            far.chart.windows
                .single()
                .qualifies,
        )
        assertTrue(
            near.chart.windows
                .single()
                .qualifies,
        )
    }

    @Test
    fun `a spot the rider does not have loads while it is looked up then says why not or that it is not found`() {
        val unknown = snapshot(fetched, spot = null)

        assertEquals(Content.Loading, state(unknown, RefreshStatus()).content)
        assertEquals(Content.Loading, state(unknown, RefreshStatus(refreshing = true, startedAt = now)).content)
        assertEquals(
            Content.Error(Res.string.error_network),
            state(unknown, RefreshStatus(finished = true, error = AppError.Network)).content,
        )
        assertEquals(Content.Missing(Missing.SPOT), state(unknown, done).content)
        assertNull(state(unknown, done).header)
    }

    @Test
    fun `a missing profile says so`() {
        assertEquals(Content.Missing(Missing.PROFILE), state(snapshot(fetched, profile = null)).content)
    }

    @Test
    fun `without hours the screen loads while a refresh runs and then shows why`() {
        val empty = snapshot(fetched, hours = emptyList())

        assertEquals(Content.Loading, state(empty, RefreshStatus()).content)
        assertEquals(Content.Loading, state(empty, RefreshStatus(refreshing = true, startedAt = now)).content)
        assertEquals(
            Content.Error(Res.string.error_network),
            state(empty, RefreshStatus(finished = true, error = AppError.Network)).content,
        )
        assertEquals(Content.Error(Res.string.spot_no_forecast), state(empty, done).content)
    }

    @Test
    fun `a refresh that worked still loads until the cache shows it`() {
        val older = snapshot(fetched - 1.hours, hours = emptyList())

        assertEquals(Content.Loading, state(older, done).content)
    }

    @Test
    fun `cached hours stay when a refresh fails and a notice says why`() {
        val offline = state(refresh = RefreshStatus(finished = true, error = AppError.Network))
        val failed = state(refresh = RefreshStatus(finished = true, error = AppError.Server(503)))

        assertIs<Content.Ready>(offline.content)
        assertEquals(RefreshNotice.OFFLINE, offline.notice)
        assertEquals(RefreshNotice.REFRESH_FAILED, failed.notice)
    }

    @Test
    fun `a forecast older than three hours is marked as getting old`() {
        assertNull(state(now = fetched + 3.hours).notice)
        assertEquals(RefreshNotice.STALE, state(now = fetched + 3.hours + 1.minutes).notice)
    }

    @Test
    fun `while a refresh runs the cached hours stay and nothing says they are getting old`() {
        val old = state(refresh = done.started(), now = fetched + 4.hours)
        val retried = state(refresh = RefreshStatus(finished = true, error = AppError.Network).started())

        assertIs<Content.Ready>(old.content)
        assertTrue(old.isRefreshing)
        assertNull(old.notice)
        // How the last refresh failed stays up while the next one runs; the view leaves its button out meanwhile.
        assertIs<Content.Ready>(retried.content)
        assertTrue(retried.isRefreshing)
        assertEquals(RefreshNotice.OFFLINE, retried.notice)
    }

    @Test
    fun `after a refresh that worked nothing says getting old until the cache shows what it fetched`() {
        val later = fetched + 4.hours
        val ended = RefreshStatus(finished = true, startedAt = later)
        val notYet = state(refresh = ended, now = later)

        assertIs<Content.Ready>(notYet.content)
        assertEquals(4.hours, notYet.updatedAgo)
        assertNull(notYet.notice)
        assertNull(state(snapshot(later), ended, now = later).notice)
        assertEquals(RefreshNotice.OFFLINE, state(refresh = ended.copy(error = AppError.Network), now = later).notice)
        // Left alone for hours after that refresh, the same cache is getting old.
        assertEquals(RefreshNotice.STALE, state(refresh = done, now = later).notice)
    }

    @Test
    fun `the selection picks the hour whose details are shown`() {
        val content = assertIs<Content.Ready>(state { it.copy(selection = Selection.Hour(at(SATURDAY, 10))) }.content)

        assertEquals(at(SATURDAY, 10), content.selected.start)
    }

    @Test
    fun `the wind over the map is the one of the selected hour in the rider's unit and at the spot's time`() {
        val ready = state()
        val opened = assertIs<Content.Ready>(ready.content)
        val later = assertIs<Content.Ready>(SpotDetailStateMapper.select(ready, Selection.Hour(at(SATURDAY, 15))).content)

        // The screen opens at the first hour worth riding.
        assertEquals(
            MapWindUi(from = Bearing(240.0), speed = WindSpeed.knots(18.0), unit = WindUnit.KNOTS, time = "13:00"),
            opened.map.wind,
        )
        assertEquals(MapWindUi(from = Bearing(240.0), speed = WindSpeed.knots(22.0), unit = WindUnit.KNOTS, time = "15:00"), later.map.wind)
        assertEquals(opened.map, later.map.copy(wind = opened.map.wind), "Only the wind changes with the hour")
    }
}
