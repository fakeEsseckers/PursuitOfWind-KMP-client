package id.esseckers.pursuitofwind.feature.spots.presentation.viewmodel

import androidx.lifecycle.viewModelScope
import id.esseckers.pursuitofwind.core.launchFinishing
import id.esseckers.pursuitofwind.core.mvi.MviViewModel
import id.esseckers.pursuitofwind.core.ticks
import id.esseckers.pursuitofwind.core.ui.SPOT_DRIVE_STEPS
import id.esseckers.pursuitofwind.core.ui.Step
import id.esseckers.pursuitofwind.core.ui.message
import id.esseckers.pursuitofwind.data.model.AppError
import id.esseckers.pursuitofwind.data.model.ForecastChoice
import id.esseckers.pursuitofwind.data.model.Outcome
import id.esseckers.pursuitofwind.data.model.Spot
import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.feature.spots.domain.entity.RemovedSpot
import id.esseckers.pursuitofwind.feature.spots.domain.repository.SpotsRepository
import id.esseckers.pursuitofwind.feature.spots.presentation.mapper.WindNowMapper
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsEffect
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsIntent
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes

/**
 * The Spots tab in MVI. It starts with the spots as the app read them last, so they are there from its first frame, and
 * while it is shown, the cached spots come in as results. It fetches them only when they never were, and when the rider
 * pulls: the rider alone changes them, and Today fetches them with the forecasts. The wind on their maps comes from those
 * cached forecasts, for the hour it is now by the [clock], which is asked every [TICK]. Changes are saved as the rider makes
 * them and show at once:
 *
 * - One save at a time per spot. Taps while it runs only change the edit in the state, and the running save sends the
 *   latest one when it is done, so quick taps cost a request or two, not one each.
 * - The repository runs the writes (saves, removals, undos) one at a time in the order they were made, and finishes
 *   each even when the rider leaves the tab meanwhile. The shared repository runs a refresh and writes from any screen
 *   one at a time, so a refresh never brings back the spots from before a write.
 * - A failed save puts the spot back as cached and says why ([SpotsEffect.SaveFailed]); a removal, which the rider
 *   confirms first, offers to undo ([SpotsEffect.Removed]), which adds the spot again.
 * - Which spots are in the daily forecast is kept on the phone, so that choice needs no connection.
 */
internal class SpotsViewModel(
    private val repository: SpotsRepository,
    private val clock: Clock,
) : MviViewModel<SpotsState, SpotsIntent, SpotsResult, SpotsEffect>(firstState(repository.latest), SpotsReducer) {
    override fun onIntent(intent: SpotsIntent) {
        when (intent) {
            SpotsIntent.Refresh -> refresh(byRider = true)
            is SpotsIntent.ChangeDrive -> changeDrive(intent.spotId, intent.step)
            is SpotsIntent.SetInForecast -> setInForecast(intent.spotId, intent.inForecast)
            is SpotsIntent.ShowTab -> dispatchResult(SpotsResult.TabShown(intent.tab))
            is SpotsIntent.AskToRemove -> dispatchResult(SpotsResult.RemovalAsked(intent.spotId))
            SpotsIntent.KeepSpot -> dispatchResult(SpotsResult.RemovalAsked(null))
            is SpotsIntent.Remove -> remove(intent.spotId)
            is SpotsIntent.Undo -> undo(intent.removed)
            is SpotsIntent.Route -> about(intent.spotId) { SpotsEffect.OpenRoute(it) }
            is SpotsIntent.Share -> about(intent.spotId) { SpotsEffect.Share(it) }
            is SpotsIntent.Leave -> postEffect(intent.toEffect())
        }
    }

    override fun bind(): Flow<SpotsResult> =
        merge(
            spots(),
            combine(repository.forecasts, clock.ticks(TICK), WindNowMapper::map).distinctUntilChanged().map { SpotsResult.WindChanged(it) },
        )

    private fun spots(): Flow<SpotsResult> =
        repository.spots
            .map<_, SpotsResult> { SpotsResult.DataChanged(it) }
            .onStart {
                emit(SpotsResult.Arrived)
                val choice = repository.spots.first()
                emit(SpotsResult.DataChanged(choice))
                if (choice.spots.updatedAt == null && !currentState.inputs.refresh.finished) refresh(byRider = false)
            }

    /** One refresh at a time; a pull while one runs joins it. */
    private fun refresh(byRider: Boolean) {
        val running = currentState.inputs.refresh.refreshing
        dispatchResult(SpotsResult.RefreshStarted(byRider))
        if (running) return
        viewModelScope.launchFinishing(
            unfinished = AppError.Unknown("Refresh did not finish"),
            work = { repository.refresh() },
        ) { error -> dispatchResult(SpotsResult.RefreshFinished(error)) }
    }

    /** From the drive the rider last asked for, so taps faster than the screen still add up. */
    private fun changeDrive(
        spotId: SpotId,
        step: Step,
    ) {
        val inputs = currentState.inputs
        val spot = inputs.spot(spotId)
        if (spotId in inputs.removing || spot == null) return
        val shown = inputs.edits[spotId] ?: spot.drive.inWholeMinutes.toInt()
        dispatchResult(SpotsResult.Edited(spotId, SPOT_DRIVE_STEPS.next(shown, step)))
        if (spotId !in inputs.saving) save(spotId)
    }

    /**
     * Saves the rider's edit of [spotId] until its last value is saved, or one fails. The edit is read from the state
     * after each request: a removal drops it, which stops the save.
     */
    private fun save(spotId: SpotId) {
        viewModelScope.launchFinishing(
            unfinished = Outcome.Failure(AppError.Unknown("Saving did not finish")),
            work = { repository.saveDrive(spotId) { currentState.inputs.edits[spotId]?.minutes } },
        ) { outcome ->
            when (outcome) {
                is Outcome.Success -> {
                    dispatchResult(SpotsResult.SaveFinished(spotId, outcome.value))
                }

                is Outcome.Failure -> {
                    dispatchResult(SpotsResult.SaveFailed(spotId))
                    postEffect(SpotsEffect.SaveFailed(outcome.error.message()))
                }
            }
        }
    }

    /** Asks the app for something about [spotId] as cached; nothing for a spot that is gone. */
    private fun about(
        spotId: SpotId,
        effect: (Spot) -> SpotsEffect,
    ) {
        currentState.inputs.spot(spotId)?.let { postEffect(effect(it)) }
    }

    private fun setInForecast(
        spotId: SpotId,
        inForecast: Boolean,
    ) {
        viewModelScope.launchFinishing(
            unfinished = AppError.Unknown("Saving did not finish"),
            work = { repository.setInForecast(spotId, inForecast) },
        ) { error -> error?.let { postEffect(SpotsEffect.SaveFailed(it.message())) } }
    }

    private fun remove(spotId: SpotId) {
        val inputs = currentState.inputs
        val spot = inputs.spot(spotId)
        if (spotId in inputs.removing || spot == null) return
        // As the rider saw it last, for "Undo".
        val removed =
            RemovedSpot(
                spot = inputs.edits[spotId]?.let { spot.copy(drive = it.minutes) } ?: spot,
                inForecast = spotId !in inputs.leftOut,
            )
        // Drops the unsent edit, so a save still running stops after its current request.
        dispatchResult(SpotsResult.RemoveStarted(spotId))
        viewModelScope.launchFinishing(
            unfinished = Outcome.Failure(AppError.Unknown("Removing did not finish")),
            work = { repository.remove(spotId) },
        ) { outcome ->
            when (outcome) {
                is Outcome.Success -> {
                    dispatchResult(SpotsResult.RemoveFinished(spotId, outcome.value))
                    postEffect(SpotsEffect.Removed(removed))
                }

                is Outcome.Failure -> {
                    dispatchResult(SpotsResult.RemoveFailed(spotId))
                    postEffect(SpotsEffect.SaveFailed(outcome.error.message()))
                }
            }
        }
    }

    /** Adds the [removed] spot again as it was. It shows again at once, marked as coming back, until that is saved. */
    private fun undo(removed: RemovedSpot) {
        val spot = removed.spot
        if (spot.id in currentState.inputs.restoring) return
        dispatchResult(SpotsResult.RestoreStarted(removed))
        viewModelScope.launchFinishing(
            unfinished = Outcome.Failure(AppError.Unknown("Restoring did not finish")),
            work = { repository.restore(removed) },
        ) { outcome ->
            when (outcome) {
                is Outcome.Success -> {
                    dispatchResult(SpotsResult.RestoreFinished(spot.id, outcome.value))
                }

                is Outcome.Failure -> {
                    dispatchResult(SpotsResult.RestoreFailed(spot.id))
                    postEffect(SpotsEffect.SaveFailed(outcome.error.message()))
                }
            }
        }
    }

    private companion object {
        val TICK = 1.minutes
    }
}

/** The tab as the rider finds it with the spots [latest] read; loading when none were read yet. */
private fun firstState(latest: ForecastChoice?): SpotsState =
    listOfNotNull(SpotsResult.Arrived, latest?.let(SpotsResult::DataChanged)).fold(SpotsState(), SpotsReducer::reduce)

/** Where the rider goes from the tab; the route takes them there. */
private fun SpotsIntent.Leave.toEffect(): SpotsEffect =
    when (this) {
        is SpotsIntent.OpenSpot -> SpotsEffect.OpenSpot(spotId)
        SpotsIntent.AddSpot -> SpotsEffect.AddSpot
        is SpotsIntent.Change -> SpotsEffect.Change(spotId)
    }
