package io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.mapper

import io.github.esseckers.pursuitofwind.core.refresh.RefreshNotice
import io.github.esseckers.pursuitofwind.core.refresh.RefreshStatus
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.error_network
import io.github.esseckers.pursuitofwind.core.resources.spot_no_forecast
import io.github.esseckers.pursuitofwind.core.ui.DayLabel
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.feature.spotdetail.BERLIN
import io.github.esseckers.pursuitofwind.feature.spotdetail.NORDSTRAND
import io.github.esseckers.pursuitofwind.feature.spotdetail.SATURDAY
import io.github.esseckers.pursuitofwind.feature.spotdetail.SUNDAY
import io.github.esseckers.pursuitofwind.feature.spotdetail.alex
import io.github.esseckers.pursuitofwind.feature.spotdetail.at
import io.github.esseckers.pursuitofwind.feature.spotdetail.domain.entity.SpotDetailSnapshotEntity
import io.github.esseckers.pursuitofwind.feature.spotdetail.nordstrand
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.AddUi
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.Selection
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailInputs
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailState.Content
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailState.Missing
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotHeaderUi
import io.github.esseckers.pursuitofwind.feature.spotdetail.snapshot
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
        val spot = nordstrand().spot

        assertTrue(ready.map.preview)
        assertEquals(spot.location, ready.map.pin)
        assertEquals(spot.water, ready.map.water)
        assertEquals(spot.location, ready.map.start.center)
        assertEquals(emptyList(), ready.map.markers)
    }

    @Test
    fun `a followed spot has no button and shows its drive`() {
        val followed = state()

        assertNull(followed.add)
        assertEquals(2.hours, followed.header?.drive)
    }

    @Test
    fun `a spot of the catalog shows its forecast judged with the usual drive without a drive in the header and can be added`() {
        val catalog = state(snapshot(fetched, spot = null, catalogSpot = nordstrand().spot))

        assertIs<Content.Ready>(catalog.content)
        assertEquals(SpotHeaderUi("Nordstrand Bay", null), catalog.header)
        assertEquals(AddUi(busy = false, error = null, drive = 60.minutes), catalog.add)
    }

    @Test
    fun `a spot of the catalog is judged with the usual drive of an hour not the rider's own`() {
        // At 13:00 the window is too short after a drive of two hours, but worth riding after one.
        val late = at(SATURDAY, 13)
        val followed = assertIs<Content.Ready>(state(now = late).content)
        val catalog = assertIs<Content.Ready>(state(snapshot(fetched, spot = null, catalogSpot = nordstrand().spot), now = late).content)

        assertFalse(
            followed.chart.windows
                .single()
                .qualifies,
        )
        assertTrue(
            catalog.chart.windows
                .single()
                .qualifies,
        )
    }

    @Test
    fun `a rider who drives less than an hour at most judges and adds a spot of the catalog with that drive`() {
        val shortDriver = alex().let { it.copy(own = it.own.copy(maxDrive = 30.minutes)) }
        val catalog = state(snapshot(fetched, spot = null, catalogSpot = nordstrand().spot, profile = shortDriver))

        val ready = assertIs<Content.Ready>(catalog.content)
        assertTrue(
            ready.chart.windows
                .single()
                .qualifies,
        )
        assertEquals(30.minutes, catalog.add?.drive)
    }

    @Test
    fun `adding shows busy a failure shows why and the button goes once the spot is added`() {
        val catalogSnapshot = snapshot(fetched, spot = null, catalogSpot = nordstrand().spot)

        assertEquals(AddUi(busy = true, error = null, drive = 60.minutes), state(catalogSnapshot) { it.copy(adding = true) }.add)
        assertEquals(
            AddUi(busy = false, error = Res.string.error_network, drive = 60.minutes),
            state(catalogSnapshot) { it.copy(addError = AppError.Network) }.add,
        )
        assertNull(state(catalogSnapshot) { it.copy(added = true) }.add)
    }

    @Test
    fun `a spot in neither list loads while it is looked up then says why not or that it is not found`() {
        val unknown = snapshot(fetched, spot = null, catalogSpot = null)

        assertEquals(Content.Loading, state(unknown, RefreshStatus()).content)
        assertEquals(Content.Loading, state(unknown, RefreshStatus(refreshing = true, startedAt = now)).content)
        assertEquals(
            Content.Error(Res.string.error_network),
            state(unknown, RefreshStatus(finished = true, error = AppError.Network)).content,
        )
        assertEquals(Content.Missing(Missing.SPOT), state(unknown, done).content)
        assertNull(state(unknown, done).header)
        assertNull(state(unknown, done).add)
    }

    @Test
    fun `a missing profile says so and has no button`() {
        val noProfile = state(snapshot(fetched, profile = null, spot = null, catalogSpot = nordstrand().spot))

        assertEquals(Content.Missing(Missing.PROFILE), noProfile.content)
        assertNull(noProfile.add)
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
        // A followed spot the catalog no longer has gets no forecast from a refresh: nothing newer is on its way.
        assertEquals(RefreshNotice.STALE, state(snapshot(fetched, catalogSpot = null), ended, now = later).notice)
    }

    @Test
    fun `the selection picks the hour whose details are shown`() {
        val content = assertIs<Content.Ready>(state { it.copy(selection = Selection.Hour(at(SATURDAY, 10))) }.content)

        assertEquals(at(SATURDAY, 10), content.selected.start)
    }
}
