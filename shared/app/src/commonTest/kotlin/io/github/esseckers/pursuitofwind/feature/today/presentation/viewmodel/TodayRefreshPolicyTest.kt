package io.github.esseckers.pursuitofwind.feature.today.presentation.viewmodel

import io.github.esseckers.pursuitofwind.core.refresh.RefreshStatus
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.feature.today.THURSDAY_8AM
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.TodayInputs
import io.github.esseckers.pursuitofwind.feature.today.todaySnapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

class TodayRefreshPolicyTest {
    private val now = THURSDAY_8AM

    private fun refreshedAgo(minutes: Int) = RefreshStatus(finished = true, startedAt = now - minutes.minutes)

    @Test
    fun `the first appearance refreshes`() {
        assertTrue(TodayRefreshPolicy.isDue(todaySnapshot(), RefreshStatus(), now))
    }

    @Test
    fun `coming back refreshes after half an hour but not before`() {
        assertFalse(TodayRefreshPolicy.isDue(todaySnapshot(), refreshedAgo(29), now))
        assertTrue(TodayRefreshPolicy.isDue(todaySnapshot(), refreshedAgo(30), now))
    }

    @Test
    fun `coming back refreshes after a failed refresh or for a spot without a forecast`() {
        val failed = refreshedAgo(1).copy(error = AppError.Network)

        assertTrue(TodayRefreshPolicy.isDue(todaySnapshot(), failed, now))
        assertTrue(TodayRefreshPolicy.isDue(todaySnapshot(forecasts = emptyMap()), refreshedAgo(1), now))
    }

    @Test
    fun `a clock set back before the last refresh refreshes again`() {
        assertTrue(TodayRefreshPolicy.isDue(todaySnapshot(), refreshedAgo(-60), now))
    }

    @Test
    fun `a spot added since the last refresh is fetched at once`() {
        val added = todaySnapshot(forecasts = emptyMap())
        val spot = added.spots.value.single()

        assertTrue(TodayRefreshPolicy.hasNewSpot(added, TodayInputs(refresh = refreshedAgo(1))))
        assertFalse(TodayRefreshPolicy.hasNewSpot(added, TodayInputs(refresh = refreshedAgo(1).copy(refreshing = true))))
        assertFalse(TodayRefreshPolicy.hasNewSpot(todaySnapshot(), TodayInputs(refresh = refreshedAgo(1))))
        assertEquals(mapOf(spot.id to spot.location), TodayRefreshPolicy.spots(added))
    }

    @Test
    fun `a spot the last refresh could not fetch waits so offline does not refresh in a loop`() {
        val failed =
            TodayInputs(
                refresh = refreshedAgo(1).copy(error = AppError.Network),
                refreshedSpots = TodayRefreshPolicy.spots(todaySnapshot()),
            )

        assertFalse(TodayRefreshPolicy.hasNewSpot(todaySnapshot(forecasts = emptyMap()), failed))
    }

    @Test
    fun `a spot moved since the last refresh is fetched at once and only once`() {
        val moved = todaySnapshot(forecasts = emptyMap())
        val before = moved.spots.value.associate { it.id to GeoPoint(54.6, 8.35) }

        assertTrue(TodayRefreshPolicy.hasNewSpot(moved, TodayInputs(refresh = refreshedAgo(1), refreshedSpots = before)))
        val asked = TodayInputs(refresh = refreshedAgo(1), refreshedSpots = TodayRefreshPolicy.spots(moved))
        assertFalse(TodayRefreshPolicy.hasNewSpot(moved, asked))
    }
}
