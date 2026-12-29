package io.github.esseckers.pursuitofwind.feature.today.presentation.mapper

import io.github.esseckers.pursuitofwind.core.refresh.RefreshNotice
import io.github.esseckers.pursuitofwind.core.refresh.RefreshStatus
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.error_network
import io.github.esseckers.pursuitofwind.core.resources.error_no_forecast
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.Cached
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.data.model.Profile
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.engine.model.ForecastHour
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.today.BERLIN
import io.github.esseckers.pursuitofwind.feature.today.SUNDAY
import io.github.esseckers.pursuitofwind.feature.today.THURSDAY_8AM
import io.github.esseckers.pursuitofwind.feature.today.alex
import io.github.esseckers.pursuitofwind.feature.today.at
import io.github.esseckers.pursuitofwind.feature.today.domain.entity.TodaySnapshotEntity
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.TodayInputs
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.TodayState
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.TodayState.Content
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.TodayState.Missing
import io.github.esseckers.pursuitofwind.feature.today.saturdayOn
import io.github.esseckers.pursuitofwind.feature.today.spot
import io.github.esseckers.pursuitofwind.feature.today.todaySnapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class TodayStateMapperTest {
    private val fetched = THURSDAY_8AM - 20.minutes
    private val nordstrand = spot("nordstrand-bay")
    private val refreshed = RefreshStatus(finished = true, startedAt = fetched)

    private val sundayNoon = at(SUNDAY, 12)

    private val neverFetched = snapshot(profile = Cached(null, null), spots = Cached(emptyList(), null), forecasts = emptyMap())

    private fun snapshot(
        profile: Cached<Profile?> = Cached(alex(), fetched),
        spots: Cached<List<Spot>> = Cached(listOf(nordstrand), fetched),
        forecasts: Map<SpotId, Cached<List<ForecastHour>>> = mapOf(nordstrand.id to Cached(saturdayOn(), fetched)),
    ) = todaySnapshot(fetched, profile, spots, forecasts)

    private fun state(
        snapshot: TodaySnapshotEntity = snapshot(),
        now: Instant = THURSDAY_8AM,
        refresh: RefreshStatus = refreshed,
        refreshedSpots: Map<SpotId, GeoPoint> = emptyMap(),
    ) = TodayStateMapper.map(TodayInputs(snapshot, now, refresh, refreshedSpots), BERLIN)

    private fun failed(forecastError: AppError) = RefreshStatus(finished = true, error = forecastError, startedAt = fetched)

    @Test
    fun `before the data and the clock arrive the screen loads`() {
        val inputs = TodayInputs(refresh = RefreshStatus(refreshing = true))

        assertEquals(TodayState(Content.Loading, isRefreshing = true, inputs = inputs), TodayStateMapper.map(inputs, BERLIN))
        assertEquals(Content.Loading, TodayStateMapper.map(TodayInputs(snapshot = snapshot()), BERLIN).content)
    }

    @Test
    fun `before the first fetch the screen loads`() {
        val loading = state(neverFetched, refresh = RefreshStatus(refreshing = true))

        assertEquals(Content.Loading, loading.content)
        assertTrue(loading.isRefreshing)
        assertEquals(Content.Loading, state(neverFetched, refresh = RefreshStatus()).content)
    }

    @Test
    fun `the state keeps the inputs it was computed from`() {
        val inputs = TodayInputs(snapshot(), THURSDAY_8AM, refreshed)

        assertEquals(inputs, TodayStateMapper.map(inputs, BERLIN).inputs)
    }

    @Test
    fun `a failed first fetch shows the error and a new attempt shows loading again`() {
        val failure = failed(forecastError = AppError.Network)

        assertEquals(Content.Error(Res.string.error_network), state(neverFetched, refresh = failure).content)
        assertEquals(Content.Loading, state(neverFetched, refresh = failure.copy(refreshing = true)).content)
    }

    @Test
    fun `a refresh that brings no forecast says so instead of loading forever`() {
        val noHours = mapOf(nordstrand.id to Cached(emptyList<ForecastHour>(), fetched))
        val onlyPastHours = mapOf(nordstrand.id to Cached(saturdayOn(), fetched))

        assertEquals(Content.Error(Res.string.error_no_forecast), state(snapshot(forecasts = noHours)).content)
        assertEquals(Content.Error(Res.string.error_no_forecast), state(snapshot(forecasts = onlyPastHours), now = sundayNoon).content)
    }

    @Test
    fun `a finished refresh still loads until the cache shows it`() {
        val older = mapOf(nordstrand.id to Cached(emptyList<ForecastHour>(), fetched - 1.hours))

        assertEquals(Content.Loading, state(snapshot(forecasts = emptyMap())).content)
        assertEquals(Content.Loading, state(snapshot(forecasts = older)).content)
    }

    @Test
    fun `a rider without a profile is asked for one`() {
        assertEquals(Content.Empty(Missing.PROFILE), state(snapshot(profile = Cached(null, fetched))).content)
    }

    @Test
    fun `a rider without a spot is asked to add one`() {
        assertEquals(Content.Empty(Missing.SPOTS), state(snapshot(spots = Cached(emptyList(), fetched))).content)
    }

    @Test
    fun `a rider with every spot out of the forecast is asked to choose one`() {
        val none = snapshot(spots = Cached(emptyList(), fetched)).copy(allLeftOut = true)

        assertEquals(Content.Empty(Missing.SPOTS_IN_FORECAST), state(none).content)
    }

    @Test
    fun `cached decisions show how old the oldest forecast is`() {
        val salt = spot("salt-lagoon")
        val older = THURSDAY_8AM - 50.minutes
        val ready =
            state(
                snapshot(
                    spots = Cached(listOf(nordstrand, salt), fetched),
                    forecasts =
                        mapOf(
                            nordstrand.id to Cached(saturdayOn(), fetched),
                            salt.id to Cached(saturdayOn(), older),
                        ),
                ),
            )

        assertIs<Content.Ready>(ready.content)
        assertEquals(50.minutes, ready.updatedAgo)
        assertNull(ready.notice)
    }

    @Test
    fun `cached decisions stay when a refresh fails and a notice says why`() {
        assertEquals(RefreshNotice.OFFLINE, state(refresh = failed(forecastError = AppError.Network)).notice)
        assertEquals(RefreshNotice.REFRESH_FAILED, state(refresh = failed(forecastError = AppError.Server(503))).notice)
        assertIs<Content.Ready>(state(refresh = failed(forecastError = AppError.Network)).content)
    }

    @Test
    fun `a forecast older than three hours is marked as getting old`() {
        assertNull(state(now = fetched + 3.hours).notice)
        assertEquals(RefreshNotice.STALE, state(now = fetched + 3.hours + 1.minutes).notice)
    }

    @Test
    fun `while a refresh runs the cached decisions stay and nothing says they are getting old`() {
        val old = state(now = fetched + 4.hours, refresh = refreshed.started())
        val retried = state(refresh = failed(forecastError = AppError.Network).started())

        assertIs<Content.Ready>(old.content)
        assertTrue(old.isRefreshing)
        assertEquals(4.hours, old.updatedAgo)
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
        val its = mapOf(nordstrand.id to nordstrand.location)
        val notYet = state(now = later, refresh = ended, refreshedSpots = its)
        val caughtUp = state(todaySnapshot(later), now = later, refresh = ended, refreshedSpots = its)
        val failedAgain = state(now = later, refresh = ended.copy(error = AppError.Network), refreshedSpots = its)

        assertIs<Content.Ready>(notYet.content)
        assertEquals(4.hours, notYet.updatedAgo)
        assertNull(notYet.notice)
        assertFalse(notYet.isRefreshing)
        assertNull(caughtUp.notice)
        assertEquals(RefreshNotice.OFFLINE, failedAgain.notice)
        // Left alone for hours after that refresh, the same cache is getting old.
        assertEquals(RefreshNotice.STALE, state(now = later, refresh = refreshed, refreshedSpots = its).notice)
    }

    @Test
    fun `a spot added since the refresh whose forecast was cached long ago is still called old`() {
        val later = fetched + 4.hours
        val ended = RefreshStatus(finished = true, startedAt = later)

        // The refresh was not for this spot: nothing newer is on its way for this one.
        assertEquals(RefreshNotice.STALE, state(now = later, refresh = ended, refreshedSpots = emptyMap()).notice)
    }
}
