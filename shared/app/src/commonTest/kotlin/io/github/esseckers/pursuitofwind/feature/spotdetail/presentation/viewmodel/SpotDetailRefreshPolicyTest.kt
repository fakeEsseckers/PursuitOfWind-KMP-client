package io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.viewmodel

import io.github.esseckers.pursuitofwind.core.refresh.RefreshStatus
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.feature.spotdetail.NORDSTRAND
import io.github.esseckers.pursuitofwind.feature.spotdetail.SATURDAY
import io.github.esseckers.pursuitofwind.feature.spotdetail.at
import io.github.esseckers.pursuitofwind.feature.spotdetail.domain.entity.SpotDetailSnapshotEntity
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailInputs
import io.github.esseckers.pursuitofwind.feature.spotdetail.snapshot
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes

class SpotDetailRefreshPolicyTest {
    private val now = at(SATURDAY, 8, 20)

    private fun due(
        snapshot: SpotDetailSnapshotEntity = snapshot(fetched = now - 10.minutes),
        refresh: RefreshStatus = RefreshStatus(),
    ) = SpotDetailRefreshPolicy.isDue(snapshot, refresh, now)

    @Test
    fun `a fresh forecast is not fetched again`() {
        assertFalse(due())
        assertFalse(due(snapshot(fetched = now - 29.minutes)))
    }

    @Test
    fun `a spot the cache does not know is looked up which the repository answers`() {
        // What a link from outside the app can ask for: any spot id at all. The refresh itself fetches no forecast of a
        // spot that is not the rider's.
        val unknown = snapshot(spot = null, hours = emptyList()).let { it.copy(forecast = it.forecast.copy(updatedAt = null)) }

        assertTrue(due(unknown))
    }

    @Test
    fun `a spot that could not be looked up is looked up again when the screen is shown again`() {
        val unknown = snapshot(spot = null, hours = emptyList()).let { it.copy(forecast = it.forecast.copy(updatedAt = null)) }

        assertTrue(due(unknown, refresh = RefreshStatus(finished = true, error = AppError.Network)))
        // A lookup that found nothing is no error either, and the spot may have been added on another device since.
        assertTrue(due(unknown, refresh = RefreshStatus(finished = true)))
    }

    @Test
    fun `a missing old or failed forecast is fetched`() {
        assertTrue(due(snapshot(fetched = now - 30.minutes)))
        assertTrue(due(snapshot(fetched = now - 10.minutes, hours = emptyList())))
        assertTrue(due(refresh = RefreshStatus(finished = true, error = AppError.Network)))
        val neverFetched = snapshot().let { it.copy(forecast = it.forecast.copy(updatedAt = null)) }
        assertTrue(due(neverFetched))
    }

    @Test
    fun `a forecast from the future after the clock was set back is fetched`() {
        assertTrue(due(snapshot(fetched = now + 5.minutes)))
    }

    @Test
    fun `a spot that moved has its forecast fetched for the new place and only once`() {
        val moved = snapshot(hours = emptyList())
        val here = requireNotNull(moved.spot.value).location
        val inputs = SpotDetailInputs(NORDSTRAND, place = GeoPoint(54.6, 8.35))

        assertTrue(SpotDetailRefreshPolicy.hasMoved(moved, inputs))
        // Its new forecast is there already, is on its way, or could not be fetched: a failure waits for a pull.
        assertFalse(SpotDetailRefreshPolicy.hasMoved(snapshot(), inputs))
        assertFalse(SpotDetailRefreshPolicy.hasMoved(moved, inputs.copy(refresh = RefreshStatus(refreshing = true))))
        assertFalse(SpotDetailRefreshPolicy.hasMoved(moved, inputs.copy(place = here)))
        assertFalse(SpotDetailRefreshPolicy.hasMoved(moved, inputs.copy(place = null)))
        assertFalse(SpotDetailRefreshPolicy.hasMoved(snapshot(spot = null, hours = emptyList()), inputs))
    }
}
