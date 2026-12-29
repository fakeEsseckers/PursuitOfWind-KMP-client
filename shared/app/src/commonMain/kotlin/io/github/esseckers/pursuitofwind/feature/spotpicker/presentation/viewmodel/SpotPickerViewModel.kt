package io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.viewmodel

import androidx.lifecycle.viewModelScope
import io.github.esseckers.pursuitofwind.core.launchFinishing
import io.github.esseckers.pursuitofwind.core.location.MyLocation
import io.github.esseckers.pursuitofwind.core.location.MyLocationDriver
import io.github.esseckers.pursuitofwind.core.mvi.MviViewModel
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spotpicker.domain.repository.SpotPickerRepository
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.model.SpotPickerEffect
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.model.SpotPickerInputs
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.model.SpotPickerIntent
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.model.SpotPickerState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.transform

/**
 * The spot picker in MVI. While it is shown, the cached catalog and followed spots come in as results; the first time
 * it shows, it fetches both, so a new rider sees the whole catalog. Choices stay a draft until
 * [SpotPickerIntent.Done], which saves what changed and finishes with [SpotPickerEffect.Finished]; it does nothing
 * while "Done" is not offered ([SpotPickerState.showDone]). A failed refresh or save is part of the state. Coordinates
 * the rider copies go out as [SpotPickerEffect.CopyCoordinates]. The "My location" button, and the camera going to the
 * rider when the picker opens, follow the rules of [MyLocation].
 *
 * @param settingUp the picker is the last step of onboarding, and not a visit from a tab to change the choice.
 */
internal class SpotPickerViewModel(
    private val repository: SpotPickerRepository,
    myLocation: MyLocation,
    settingUp: Boolean,
) : MviViewModel<SpotPickerState, SpotPickerIntent, SpotPickerResult, SpotPickerEffect>(
        SpotPickerState(inputs = SpotPickerInputs(settingUp = settingUp)),
        SpotPickerReducer,
    ) {
    private val location =
        MyLocationDriver(
            myLocation,
            viewModelScope,
            current = { currentState.inputs.location },
        ) { dispatchResult(SpotPickerResult.Location(it)) }

    override fun onIntent(intent: SpotPickerIntent) {
        when (intent) {
            is SpotPickerIntent.Location -> {
                location.handle(intent.intent)
            }

            is SpotPickerIntent.Toggle -> {
                dispatchResult(SpotPickerResult.Toggled(intent.spotId))
            }

            is SpotPickerIntent.ChangeDrive -> {
                dispatchResult(SpotPickerResult.DriveChanged(intent.spotId, intent.step))
            }

            SpotPickerIntent.Refresh -> {
                dispatchResult(SpotPickerResult.MapChange.BaseMapRetried)
                refresh(asked = true)
            }

            SpotPickerIntent.Done -> {
                done()
            }

            is SpotPickerIntent.Show -> {
                dispatchResult(SpotPickerResult.MapChange.ViewChosen(intent.view))
            }

            is SpotPickerIntent.PickOnMap -> {
                dispatchResult(SpotPickerResult.MapChange.Picked(intent.spotId))
            }

            SpotPickerIntent.TapMap -> {
                dispatchResult(SpotPickerResult.MapChange.Picked(null))
            }

            is SpotPickerIntent.BaseMap -> {
                dispatchResult(SpotPickerResult.MapChange.BaseMapLoaded(intent.loaded))
            }

            SpotPickerIntent.RetryBaseMap -> {
                dispatchResult(SpotPickerResult.MapChange.BaseMapRetried)
            }

            is SpotPickerIntent.CopyCoordinates -> {
                copyCoordinates(intent.spotId)
            }
        }
    }

    override fun bind(): Flow<SpotPickerResult> =
        merge(
            repository.snapshot
                .map<_, SpotPickerResult> { SpotPickerResult.DataChanged(it) }
                .onStart { if (!currentState.inputs.refresh.finished) refresh(asked = false) },
            // The one-time question comes up when the map does (also when the rider switches to it), not over a list.
            select { it.showsMap }.filter { it }.transform<Boolean, SpotPickerResult> { location.opened() },
        )

    /**
     * One refresh at a time; a tap while one runs joins it, and none starts while saving. A refresh already running when
     * the rider saves cannot undo the save: the data layer writes the followed spots one change at a time.
     */
    private fun refresh(asked: Boolean) {
        if (currentState.inputs.refresh.refreshing || currentState.saving) return
        dispatchResult(SpotPickerResult.RefreshStarted)
        viewModelScope.launchFinishing(
            unfinished = AppError.Unknown("Refresh did not finish"),
            work = { repository.refresh(asked) },
        ) { error -> dispatchResult(SpotPickerResult.RefreshFinished(error)) }
    }

    private fun copyCoordinates(spotId: SpotId) {
        val spots = (currentState.content as? SpotPickerState.Content.Ready)?.spots.orEmpty()
        spots.firstOrNull { it.id == spotId }?.let { postEffect(SpotPickerEffect.CopyCoordinates(it.coordinates)) }
    }

    /**
     * Saves what changed, then finishes; with nothing left to save (the end of onboarding, or after a spot added on the
     * map) finishes at once. One save at a time. With no spot chosen there is nothing to finish with: the picker is not
     * left this way.
     */
    private fun done() {
        if (currentState.saving || !currentState.showDone) return
        val changes = currentState.changes
        if (changes.isEmpty()) {
            postEffect(SpotPickerEffect.Finished)
            return
        }
        dispatchResult(SpotPickerResult.SaveStarted)
        viewModelScope.launchFinishing(
            unfinished = AppError.Unknown("Saving did not finish"),
            work = { repository.save(changes) },
        ) { error ->
            dispatchResult(SpotPickerResult.SaveFinished(error))
            if (error == null) postEffect(SpotPickerEffect.Finished)
        }
    }
}
