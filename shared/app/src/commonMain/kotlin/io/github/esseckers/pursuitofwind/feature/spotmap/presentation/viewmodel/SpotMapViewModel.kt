package io.github.esseckers.pursuitofwind.feature.spotmap.presentation.viewmodel

import androidx.lifecycle.viewModelScope
import io.github.esseckers.pursuitofwind.core.launchFinishing
import io.github.esseckers.pursuitofwind.core.location.MyLocation
import io.github.esseckers.pursuitofwind.core.location.MyLocationDriver
import io.github.esseckers.pursuitofwind.core.mvi.MviViewModel
import io.github.esseckers.pursuitofwind.core.platform.ClipboardReader
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spotmap.domain.entity.SpotFormEntity
import io.github.esseckers.pursuitofwind.feature.spotmap.domain.entity.SpotMapSnapshotEntity
import io.github.esseckers.pursuitofwind.feature.spotmap.domain.repository.SpotMapRepository
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.mapper.SpotMapStateMapper
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapEffect
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapInputs
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapIntent
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapPanel
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlin.time.Duration.Companion.minutes

/**
 * The map of the rider's spots in MVI. A new spot takes three steps: where the rider launches (the map moved under a pin,
 * or coordinates, a link or a message read by [readPlace][io.github.esseckers.pursuitofwind.core.link.readPlace]), where the
 * water is, and the name with the drive from home. The same form changes a spot ([editing]), and a map opened on one
 * ([showing]) shows it and the rider's others. While the map is shown the cached spots come in as results; the first time
 * it shows, it fetches them. A spot added or changed closes the map ([SpotMapEffect]); a failed one stays on it with the
 * reason. The "My location" button, and the camera going to the rider when the map opens to add a spot, follow the rules
 * of [MyLocation].
 *
 * @param settingUp the map is the last step of setting up, which needs a spot. A rider whose account has one after all
 *   (this device had not fetched it yet) need not add another: the map closes.
 * @param clipboard read only when the rider asks to paste.
 */
internal class SpotMapViewModel(
    private val repository: SpotMapRepository,
    editing: SpotId?,
    showing: SpotId?,
    private val settingUp: Boolean,
    myLocation: MyLocation,
    private val clipboard: ClipboardReader,
) : MviViewModel<SpotMapState, SpotMapIntent, SpotMapResult, SpotMapEffect>(
        initialState = SpotMapStateMapper.map(SpotMapInputs.opened(editing, showing)),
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
            SpotMapIntent.PastePlace -> dispatchResult(SpotMapResult.Placing.Pasted(clipboard.text()))
            SpotMapIntent.UseNearby -> if (currentState.panel is SpotMapPanel.Nearby) close(SpotMapEffect.Finished)
            else -> resultOf(intent)?.let(::dispatchResult)
        }
    }

    private fun close(effect: SpotMapEffect) {
        if (closed) return
        closed = true
        postEffect(effect)
    }

    /** Not under the hands of a rider who has begun to add one: they finish it, or say that it is the one they have. */
    private fun closeIfSetUp(snapshot: SpotMapSnapshotEntity) {
        val begun = currentState.inputs.run { draft != null || entry.text.isNotEmpty() }
        if (settingUp && snapshot.spots.isNotEmpty() && !begun) close(SpotMapEffect.Finished)
    }

    /** What an intent that only changes the state comes to; null for the ones that do work ([onIntent]). */
    private fun resultOf(intent: SpotMapIntent): SpotMapResult? =
        when (intent) {
            is SpotMapIntent.Answer -> answered(intent)
            SpotMapIntent.Next -> SpotMapResult.Stepping.Forward
            SpotMapIntent.Back -> SpotMapResult.Stepping.Back
            SpotMapIntent.MovePlace -> SpotMapResult.Stepping.MoveStarted
            is SpotMapIntent.SelectSpot -> SpotMapResult.Choosing.Selected(intent.spotId)
            SpotMapIntent.EditSelected -> SpotMapResult.Choosing.EditStarted
            is SpotMapIntent.BaseMap -> SpotMapResult.BaseMap.Loaded(intent.loaded)
            SpotMapIntent.RetryBaseMap -> SpotMapResult.BaseMap.Retried
            SpotMapIntent.Save, SpotMapIntent.Refresh, SpotMapIntent.PastePlace, SpotMapIntent.UseNearby -> null
            is SpotMapIntent.Location -> null
        }

    /** The answer to what a step asks for. */
    private fun answered(answer: SpotMapIntent.Answer): SpotMapResult =
        when (answer) {
            is SpotMapIntent.ChooseSource -> SpotMapResult.Placing.SourceChosen(answer.source)
            is SpotMapIntent.PlaceHere -> SpotMapResult.Placing.Placed(answer.point)
            is SpotMapIntent.TypePlace -> SpotMapResult.Placing.Typed(answer.text)
            SpotMapIntent.AdjustOnMap -> SpotMapResult.Placing.Adjusted
            is SpotMapIntent.TapWater -> SpotMapResult.Shoring.Tapped(answer.point)
            is SpotMapIntent.ChooseWater -> SpotMapResult.Shoring.SideChosen(answer.side)
            SpotMapIntent.AddHere -> SpotMapResult.Shoring.AddedHere
            is SpotMapIntent.Rename -> SpotMapResult.Describing.Renamed(answer.name)
            is SpotMapIntent.ChangeDrive -> SpotMapResult.Describing.DriveChanged(answer.step)
        }

    override fun bind(): Flow<SpotMapResult> =
        repository.snapshot
            .onEach(::closeIfSetUp)
            .map<_, SpotMapResult> { SpotMapResult.DataChanged(it) }
            .onStart {
                if (!currentState.inputs.refresh.finished) refresh()
                if (currentState.inputs.adding) location.opened()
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

    /** Saves the spot being placed or changed, once it has a name. */
    private fun save() {
        val inputs = currentState.inputs
        // The panel says when a spot can be saved: with a name, and no save running.
        val draft = inputs.draft?.takeIf { (currentState.panel as? SpotMapPanel.Details)?.canSave == true }
        val water = draft?.water ?: return
        val spot = SpotFormEntity(draft.name.trim(), draft.pin, water)
        dispatchResult(SpotMapResult.Saving.Started)
        viewModelScope.launchFinishing(
            unfinished = AppError.Unknown("Saving did not finish"),
            work = {
                if (inputs.editing == null) {
                    repository.add(spot, inputs.formDrive.minutes)
                } else {
                    repository.change(inputs.editing, spot, inputs.editedDrive?.minutes)
                }
            },
        ) { error ->
            when {
                error != null -> dispatchResult(SpotMapResult.Saving.Failed(error))
                inputs.editing == null -> close(SpotMapEffect.Added)
                else -> close(SpotMapEffect.Finished)
            }
        }
    }
}
