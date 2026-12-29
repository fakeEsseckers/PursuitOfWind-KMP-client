package io.github.esseckers.pursuitofwind.feature.spotmap.presentation.viewmodel

import androidx.lifecycle.viewModelScope
import io.github.esseckers.pursuitofwind.core.launchFinishing
import io.github.esseckers.pursuitofwind.core.location.MyLocation
import io.github.esseckers.pursuitofwind.core.location.MyLocationDriver
import io.github.esseckers.pursuitofwind.core.mvi.MviViewModel
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spotmap.domain.entity.SpotFormEntity
import io.github.esseckers.pursuitofwind.feature.spotmap.domain.entity.SpotMapSnapshotEntity
import io.github.esseckers.pursuitofwind.feature.spotmap.domain.repository.SpotMapRepository
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapEffect
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapInputs
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapIntent
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapPanel
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.datetime.TimeZone
import kotlin.time.Duration.Companion.minutes

/**
 * The map of the rider's spots in MVI. A long press places a new spot's pin and a tap shows where its water lies; it is
 * saved with a name and the drive from home. A tap on a marker selects that spot, which can then be changed ([editing]
 * opens the map on it). While the map is shown the cached spots come in as results; the first time it shows, it fetches
 * them. A spot saved or changed closes the map ([SpotMapEffect.Finished]); a failed one stays on it with the reason. The
 * "My location" button, and the camera going to the rider when the map opens, follow the rules of [MyLocation]; a map
 * opened to change a spot, or opened on one ([showing]), opens on it and asks nothing.
 *
 * @param deviceZone the device's time zone, which a new spot gets unless the server knows better from its place.
 * @param settingUp the map is the last step of setting up, which needs a spot. A rider whose account has one after all
 *   (this device had not fetched it yet) need not add another: the map closes.
 */
internal class SpotMapViewModel(
    private val repository: SpotMapRepository,
    private val deviceZone: TimeZone,
    editing: SpotId?,
    showing: SpotId?,
    private val settingUp: Boolean,
    myLocation: MyLocation,
) : MviViewModel<SpotMapState, SpotMapIntent, SpotMapResult, SpotMapEffect>(
        initialState =
            SpotMapState(
                inputs = SpotMapInputs(editing = editing, editOnly = editing != null, showing = showing, selected = showing),
            ),
        reducer = SpotMapReducer,
    ) {
    private val location =
        MyLocationDriver(
            myLocation,
            viewModelScope,
            current = { currentState.inputs.location },
        ) { dispatchResult(SpotMapResult.Location(it)) }

    /** The map closes once: more data, or a save, that comes in while it closes does not close it again. */
    private var closed = false

    override fun onIntent(intent: SpotMapIntent) {
        when (intent) {
            is SpotMapIntent.Location -> location.handle(intent.intent)
            SpotMapIntent.Save -> save()
            SpotMapIntent.Refresh -> refreshAll()
            else -> resultOf(intent)?.let(::dispatchResult)
        }
        // A spot that came in while the rider was placing one closes the map only once they gave that up, or said that it
        // is the one they meant.
        currentState.inputs.snapshot?.let(::closeIfSetUp)
    }

    private fun close() {
        if (closed) return
        closed = true
        postEffect(SpotMapEffect.Finished)
    }

    private fun closeIfSetUp(snapshot: SpotMapSnapshotEntity) {
        if (settingUp && snapshot.spots.isNotEmpty() && currentState.inputs.draft == null) close()
    }

    /** What an intent that only changes the state comes to; null for the ones that do work ([onIntent]). */
    private fun resultOf(intent: SpotMapIntent): SpotMapResult? =
        when (intent) {
            is SpotMapIntent.LongPress -> SpotMapResult.Placing.LongPressed(intent.point)
            is SpotMapIntent.Tap -> SpotMapResult.Placing.Tapped(intent.point)
            is SpotMapIntent.Rename -> SpotMapResult.Placing.Renamed(intent.name)
            is SpotMapIntent.ChangeDrive -> SpotMapResult.Placing.DriveChanged(intent.step)
            SpotMapIntent.AddHere -> SpotMapResult.Placing.AddedHere
            SpotMapIntent.Cancel -> SpotMapResult.Placing.Cancelled
            is SpotMapIntent.SelectSpot -> SpotMapResult.Choosing.Selected(intent.spotId)
            SpotMapIntent.UseNearby -> SpotMapResult.Choosing.UsedNearby
            SpotMapIntent.EditSelected -> SpotMapResult.Choosing.EditStarted
            is SpotMapIntent.BaseMap -> SpotMapResult.BaseMap.Loaded(intent.loaded)
            SpotMapIntent.RetryBaseMap -> SpotMapResult.BaseMap.Retried
            SpotMapIntent.Save, SpotMapIntent.Refresh, is SpotMapIntent.Location -> null
        }

    override fun bind(): Flow<SpotMapResult> =
        repository.snapshot
            .onEach(::closeIfSetUp)
            .map<_, SpotMapResult> { SpotMapResult.DataChanged(it) }
            .onStart {
                if (!currentState.inputs.refresh.finished) refresh()
                if (!currentState.inputs.editOnly && currentState.inputs.showing == null) location.opened()
            }

    /** The spots, and the base map if it did not load. */
    private fun refreshAll() {
        refresh()
        if (currentState.baseMapFailed) dispatchResult(SpotMapResult.BaseMap.Retried)
    }

    /** One refresh at a time; a tap while one runs joins it. */
    private fun refresh() {
        if (currentState.inputs.refresh.refreshing) return
        dispatchResult(SpotMapResult.RefreshStarted)
        viewModelScope.launchFinishing(
            unfinished = AppError.Unknown("Refresh did not finish"),
            work = { repository.refresh() },
        ) { error -> dispatchResult(SpotMapResult.RefreshFinished(error)) }
    }

    /** Saves the spot being placed or changed, once it has water and a name. */
    private fun save() {
        val inputs = currentState.inputs
        // The panel says when a spot can be saved: with water and a name, and no save running.
        val draft = inputs.draft?.takeIf { (currentState.panel as? SpotMapPanel.Draft)?.canSave == true }
        val water = draft?.water ?: return
        val spot = SpotFormEntity(draft.name.trim(), draft.pin, water)
        dispatchResult(SpotMapResult.Saving.Started)
        viewModelScope.launchFinishing(
            unfinished = AppError.Unknown("Saving did not finish"),
            work = {
                if (inputs.editing == null) {
                    repository.add(spot, inputs.formDrive.minutes, deviceZone)
                } else {
                    repository.change(inputs.editing, spot, inputs.editedDrive?.minutes)
                }
            },
        ) { error -> if (error == null) close() else dispatchResult(SpotMapResult.Saving.Failed(error)) }
    }
}
