package io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.viewmodel

import io.github.esseckers.pursuitofwind.core.map.CatalogView
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.error_server
import io.github.esseckers.pursuitofwind.core.ui.Step
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.Cached
import io.github.esseckers.pursuitofwind.feature.spotpicker.FETCHED_AT
import io.github.esseckers.pursuitofwind.feature.spotpicker.following
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.model.SpotPickerState
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.model.SpotPickerState.Content
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.preview.SpotPickerPreviewData.dune
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.preview.SpotPickerPreviewData.nordstrand
import io.github.esseckers.pursuitofwind.feature.spotpicker.snapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class SpotPickerReducerTest {
    private val loaded =
        reduce(SpotPickerResult.DataChanged(snapshot(following(nordstrand, 2.hours))), SpotPickerResult.RefreshFinished(null))

    private fun reduce(
        vararg results: SpotPickerResult,
        from: SpotPickerState = SpotPickerState(),
    ): SpotPickerState = results.fold(from, SpotPickerReducer::reduce)

    private fun SpotPickerState.spot(id: String) = (content as Content.Ready).spots.single { it.id.value == id }

    /** The picker with Nordstrand Bay followed at [drive]. */
    private fun drivenFrom(drive: Duration): SpotPickerState =
        reduce(SpotPickerResult.DataChanged(snapshot(following(nordstrand, drive))), SpotPickerResult.RefreshFinished(null))

    /** Nordstrand Bay's drive after one [step] from this state. */
    private fun SpotPickerState.stepped(step: Step): Duration =
        reduce(SpotPickerResult.DriveChanged(nordstrand.id, step), from = this).spot("nordstrand-bay").drive

    @Test
    fun `a tap chooses a spot and a second one unchooses it`() {
        val chosen = reduce(SpotPickerResult.Toggled(dune.id), from = loaded)
        val unchosen = reduce(SpotPickerResult.Toggled(dune.id), from = chosen)

        assertTrue(chosen.spot("dune-point").selected)
        assertEquals(2, chosen.selectedCount)
        assertTrue(chosen.hasChanges)
        assertFalse(unchosen.spot("dune-point").selected)
        assertFalse(unchosen.hasChanges)
    }

    @Test
    fun `done is offered only while a spot is chosen`() {
        val none = reduce(SpotPickerResult.Toggled(nordstrand.id), from = loaded)
        val one = reduce(SpotPickerResult.Toggled(dune.id), from = none)

        assertTrue(loaded.showDone)
        assertFalse(none.showDone)
        assertTrue(one.showDone)
        assertFalse(SpotPickerState().showDone)
    }

    @Test
    fun `the add button shows with a catalog or an empty one and not while loading or failed`() {
        val empty =
            reduce(
                SpotPickerResult.DataChanged(snapshot().copy(catalog = Cached(emptyList(), FETCHED_AT))),
                SpotPickerResult.RefreshFinished(null),
            )
        val failed =
            reduce(
                SpotPickerResult.DataChanged(snapshot().copy(catalog = Cached(emptyList(), null))),
                SpotPickerResult.RefreshFinished(AppError.Network),
            )

        assertTrue(loaded.showAddSpot)
        assertTrue(reduce(SpotPickerResult.Toggled(nordstrand.id), from = loaded).showAddSpot)
        assertTrue(empty.content is Content.Empty)
        assertTrue(empty.showAddSpot)
        assertTrue(failed.content is Content.Error)
        assertFalse(failed.showAddSpot)
        assertFalse(SpotPickerState().showAddSpot)
    }

    @Test
    fun `the drive of a followed spot steps a quarter hour from where it was`() {
        val longer = reduce(SpotPickerResult.DriveChanged(nordstrand.id, Step.UP), from = loaded)
        val shorter = reduce(SpotPickerResult.DriveChanged(nordstrand.id, Step.DOWN), from = loaded)

        assertEquals(135.minutes, longer.spot("nordstrand-bay").drive)
        assertTrue(longer.spot("nordstrand-bay").selected)
        assertEquals(105.minutes, shorter.spot("nordstrand-bay").drive)
    }

    @Test
    fun `the drive stops at no drive and at a day trip even off the quarter hour`() {
        assertEquals(0.minutes, drivenFrom(10.minutes).stepped(Step.DOWN))
        assertEquals(12.hours, drivenFrom(710.minutes).stepped(Step.UP))
    }

    @Test
    fun `a drive longer than the plus button reaches steps down from where it is`() {
        val far = drivenFrom(15.hours)

        assertFalse(far.spot("nordstrand-bay").canLengthen)
        assertEquals(885.minutes, far.stepped(Step.DOWN))
        assertEquals(15.hours, far.stepped(Step.UP))
    }

    @Test
    fun `choices stay on top of the cache until it shows them saved`() {
        val chosen = reduce(SpotPickerResult.Toggled(dune.id), from = loaded)
        val saved =
            reduce(
                SpotPickerResult.SaveStarted,
                SpotPickerResult.DataChanged(snapshot(following(nordstrand, 2.hours), following(dune, 1.hours))),
                SpotPickerResult.SaveFinished(null),
                from = chosen,
            )

        assertTrue(saved.spot("dune-point").selected)
        assertFalse(saved.hasChanges)
        assertFalse(saved.saving)
    }

    @Test
    fun `a failed save says why and keeps the choices`() {
        val failed =
            reduce(
                SpotPickerResult.Toggled(dune.id),
                SpotPickerResult.SaveStarted,
                SpotPickerResult.SaveFinished(AppError.Server(503)),
                from = loaded,
            )
        val again = reduce(SpotPickerResult.SaveStarted, from = failed)

        assertEquals(Res.string.error_server, failed.saveError)
        assertTrue(failed.hasChanges)
        assertNull(again.saveError)
        assertTrue(again.saving)
    }

    @Test
    fun `a refresh is remembered as finished so the picker does not fetch again on return`() {
        val started = reduce(SpotPickerResult.RefreshStarted)
        val finished = reduce(SpotPickerResult.RefreshFinished(AppError.Network), from = started)

        assertTrue(started.isRefreshing)
        assertFalse(finished.isRefreshing)
        assertTrue(finished.inputs.refresh.finished)
        assertEquals(AppError.Network, finished.inputs.refresh.error)
    }

    @Test
    fun `equal content keeps its instance so unchanged rows skip recomposition`() {
        val refreshing = reduce(SpotPickerResult.RefreshStarted, from = loaded)

        assertSame(loaded.content, refreshing.content)
    }

    @Test
    fun `the map shows a spot picked on it and a tap beside the spots puts it away`() {
        val onList = reduce(SpotPickerResult.MapChange.ViewChosen(CatalogView.LIST), from = loaded)
        val onMap = reduce(SpotPickerResult.MapChange.ViewChosen(CatalogView.MAP), from = onList)
        val picked = reduce(SpotPickerResult.MapChange.Picked(dune.id), from = onMap)
        val putAway = reduce(SpotPickerResult.MapChange.Picked(null), from = picked)
        val back = reduce(SpotPickerResult.MapChange.ViewChosen(CatalogView.LIST), from = picked)

        // The picker opens on the map.
        assertEquals(CatalogView.MAP, loaded.view)
        assertEquals(CatalogView.LIST, onList.view)
        assertEquals(CatalogView.MAP, onMap.view)
        assertEquals(dune.id, picked.mapSpot?.id)
        assertNull(putAway.mapSpot)
        assertEquals(CatalogView.LIST, back.view)
    }

    @Test
    fun `a spot chosen on the map is chosen in the list and stands out on the map`() {
        val picked =
            reduce(SpotPickerResult.MapChange.ViewChosen(CatalogView.MAP), SpotPickerResult.MapChange.Picked(dune.id), from = loaded)

        val chosen = reduce(SpotPickerResult.Toggled(dune.id), SpotPickerResult.DriveChanged(dune.id, Step.UP), from = picked)

        assertTrue(chosen.spot("dune-point").selected)
        assertEquals(chosen.spot("dune-point"), chosen.mapSpot)
        assertTrue(
            chosen.map
                ?.markers
                ?.single { it.id == dune.id }
                ?.followed == true,
        )
        assertTrue(chosen.hasChanges)
    }

    @Test
    fun `a map that did not load says so until another attempt`() {
        val failed = reduce(SpotPickerResult.MapChange.BaseMapLoaded(loaded = false), from = loaded)
        val retried = reduce(SpotPickerResult.MapChange.BaseMapRetried, from = failed)
        val loadedAgain = reduce(SpotPickerResult.MapChange.BaseMapLoaded(loaded = true), from = retried)

        assertTrue(failed.baseMapFailed)
        assertFalse(retried.baseMapFailed)
        assertEquals(1, retried.map?.attempt)
        assertFalse(loadedAgain.baseMapFailed)
    }

    @Test
    fun `a map that loaded is not loaded again`() {
        val shown = reduce(SpotPickerResult.MapChange.BaseMapLoaded(loaded = true), from = loaded)

        val retried = reduce(SpotPickerResult.MapChange.BaseMapRetried, from = shown)

        assertEquals(0, retried.map?.attempt)
        assertEquals(shown, retried)
    }
}
