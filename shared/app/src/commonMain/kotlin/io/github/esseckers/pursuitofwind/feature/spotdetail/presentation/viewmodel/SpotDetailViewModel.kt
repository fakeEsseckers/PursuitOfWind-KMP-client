package io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.viewmodel

import androidx.lifecycle.viewModelScope
import io.github.esseckers.pursuitofwind.core.launchFinishing
import io.github.esseckers.pursuitofwind.core.mvi.MviViewModel
import io.github.esseckers.pursuitofwind.core.ticks
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spotdetail.domain.repository.SpotDetailRepository
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.Selection
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailInputs
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailIntent
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.datetime.LocalDate
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * One spot's hourly forecast for one day in MVI. Opened at [date] (local to the spot) it shows that day, otherwise
 * today; the first window worth riding on it is chosen first. While the screen is shown, the cached data and the
 * ticking [clock] come in as results, so passed hours leave today's chart. The forecast is refreshed as the screen
 * appears when [SpotDetailRefreshPolicy] says so, and on [SpotDetailIntent.Refresh]. A spot the rider does not follow
 * shows too, and [SpotDetailIntent.Add] follows it with the usual drive. No one-off effects: going back is the view's.
 */
internal class SpotDetailViewModel(
    private val repository: SpotDetailRepository,
    private val spotId: SpotId,
    private val clock: Clock,
    date: LocalDate?,
) : MviViewModel<SpotDetailState, SpotDetailIntent, SpotDetailResult, Nothing>(
        initialState = SpotDetailState(SpotDetailInputs(spotId, date)),
        reducer = SpotDetailReducer(),
    ) {
    override fun onIntent(intent: SpotDetailIntent) {
        when (intent) {
            SpotDetailIntent.Refresh -> refresh()
            is SpotDetailIntent.SelectHour -> dispatchResult(SpotDetailResult.Selected(Selection.Hour(intent.start)))
            is SpotDetailIntent.BaseMap -> dispatchResult(SpotDetailResult.BaseMapLoaded(intent.loaded))
            SpotDetailIntent.Add -> add()
        }
    }

    override fun bind(): Flow<SpotDetailResult> =
        merge(
            repository.snapshot(spotId).map { SpotDetailResult.DataChanged(it) },
            clock.ticks(TICK).map { SpotDetailResult.ClockTicked(it) },
        ).onStart { refreshIfDue() }

    private suspend fun refreshIfDue() {
        if (SpotDetailRefreshPolicy.isDue(repository.snapshot(spotId).first(), currentState.inputs.refresh, clock.now())) refresh()
    }

    /** One refresh at a time; a pull while one runs joins it. */
    private fun refresh() {
        if (currentState.inputs.refresh.refreshing) return
        // Cache stamps are stored in milliseconds; a finer start would never count as reflected in them.
        dispatchResult(SpotDetailResult.RefreshStarted(at = Instant.fromEpochMilliseconds(clock.now().toEpochMilliseconds())))
        viewModelScope.launchFinishing(
            unfinished = AppError.Unknown("Refresh did not finish"),
            work = { repository.refresh(spotId) },
        ) { error -> dispatchResult(SpotDetailResult.RefreshFinished(error)) }
    }

    /**
     * Follows the spot as a favorite with the drive the screen judged it with; one at a time, and only a spot the rider
     * does not follow yet.
     */
    private fun add() {
        val add = currentState.add
        if (currentState.inputs.adding || add == null) return
        dispatchResult(SpotDetailResult.AddStarted)
        viewModelScope.launchFinishing(
            unfinished = AppError.Unknown("Adding did not finish"),
            work = { repository.follow(spotId, add.drive) },
        ) { error -> dispatchResult(SpotDetailResult.AddFinished(error)) }
    }

    private companion object {
        /** How often the hours are worked out again, so the window and "now" on the chart stay true. */
        val TICK = 1.minutes
    }
}
