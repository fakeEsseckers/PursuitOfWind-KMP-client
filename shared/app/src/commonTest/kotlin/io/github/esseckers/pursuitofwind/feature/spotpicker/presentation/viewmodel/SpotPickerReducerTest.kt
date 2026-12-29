package io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.viewmodel

import io.github.esseckers.pursuitofwind.core.map.CatalogView
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.error_server
import io.github.esseckers.pursuitofwind.core.ui.Step
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.Cached
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spotpicker.CATALOG
import io.github.esseckers.pursuitofwind.feature.spotpicker.FETCHED_AT
import io.github.esseckers.pursuitofwind.feature.spotpicker.domain.entity.SpotPickerSnapshotEntity
import io.github.esseckers.pursuitofwind.feature.spotpicker.following
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.model.SpotPickerInputs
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
    fun `on a visit done is offered once something changed and only while a spot is chosen`() {
        val added = reduce(SpotPickerResult.Toggled(dune.id), from = loaded)
        val takenBack = reduce(SpotPickerResult.Toggled(dune.id), from = added)
        val longer = reduce(SpotPickerResult.DriveChanged(nordstrand.id, Step.UP), from = loaded)
        val none = reduce(SpotPickerResult.Toggled(nordstrand.id), from = loaded)
        val another = reduce(SpotPickerResult.Toggled(dune.id), from = none)

        // Nordstrand Bay is followed, and nothing was touched: there is nothing to be done with.
        assertFalse(loaded.showDone)
        assertTrue(added.showDone)
        assertFalse(takenBack.showDone)
        assertTrue(longer.showDone)
        // A change, and no spot left: the picker is not left this way.
        assertTrue(none.hasChanges)
        assertFalse(none.showDone)
        assertTrue(another.showDone)
        assertFalse(SpotPickerState().showDone)
    }

    @Test
    fun `a spot added on the map in this visit is something to be done with though it is saved already`() {
        val back = reduce(withAdded(), from = loaded)
        // The picker's own refresh may still be on its way when the rider comes back from the map.
        val early = reduce(SpotPickerResult.RefreshStarted, withAdded(), SpotPickerResult.RefreshFinished(null), from = loaded)

        assertFalse(back.hasChanges)
        assertTrue(back.showDone)
        assertTrue(early.showDone)
        // It stays so through what comes after.
        assertTrue(reduce(SpotPickerResult.RefreshStarted, SpotPickerResult.RefreshFinished(null), from = back).showDone)
    }

    @Test
    fun `a favorite of a spot the phone knew when the picker opened is not something the rider did here`() {
        // A star set on another screen that lands late, or one the server has and the cache had missed.
        val late = reduce(withDune(), from = loaded)
        // A spot somebody else added, which a refresh brings, is not the rider's either: it is not a favorite.
        val someoneElses = reduce(withAdded(favorite = false), from = loaded)

        assertEquals(CATALOG.map { it.id }.toSet(), loaded.inputs.knownAtOpening)
        assertFalse(loaded.showDone)
        assertFalse(late.inputs.spotAdded)
        assertFalse(late.showDone)
        assertFalse(someoneElses.inputs.spotAdded)
        assertFalse(someoneElses.showDone)
        assertFalse(SpotPickerState().inputs.spotAdded)
    }

    @Test
    fun `a save that is running keeps done to its end though the cache already shows what it wrote`() {
        val saving = reduce(SpotPickerResult.Toggled(dune.id), SpotPickerResult.SaveStarted, from = loaded)
        val written = reduce(withDune(), from = saving)

        assertFalse(written.hasChanges)
        assertTrue(written.saving)
        assertTrue(written.showDone)
    }

    @Test
    fun `a change of the choice takes away what the last save failed on`() {
        val failed =
            reduce(
                SpotPickerResult.Toggled(dune.id),
                SpotPickerResult.SaveStarted,
                SpotPickerResult.SaveFinished(AppError.Network),
                from = loaded,
            )
        val takenBack = reduce(SpotPickerResult.Toggled(dune.id), from = failed)
        val driven = reduce(SpotPickerResult.DriveChanged(dune.id, Step.UP), from = failed)

        assertTrue(failed.saveError != null && failed.showDone)
        // Nothing is left to save: neither the button nor a message over where it was.
        assertFalse(takenBack.showDone)
        assertNull(takenBack.saveError)
        assertNull(driven.saveError)
        assertTrue(driven.showDone)
    }

    @Test
    fun `a choice made while a save runs is not taken so the save keeps its button and its reason`() {
        val saving = reduce(SpotPickerResult.Toggled(dune.id), SpotPickerResult.SaveStarted, from = loaded)
        val tapped =
            reduce(
                SpotPickerResult.Toggled(dune.id),
                SpotPickerResult.Toggled(nordstrand.id),
                SpotPickerResult.DriveChanged(dune.id, Step.UP),
                from = saving,
            )
        val failed = reduce(SpotPickerResult.SaveFinished(AppError.Network), from = tapped)

        assertEquals(saving.inputs.choices, tapped.inputs.choices)
        assertTrue(tapped.showDone)
        // The reason has the button it belongs to.
        assertTrue(failed.saveError != null && failed.showDone)
    }

    /** The followed spots with Dune Point among them, as the cache tells the picker. */
    private fun withDune(favorite: Boolean = true) =
        SpotPickerResult.DataChanged(snapshot(following(nordstrand, 2.hours), following(dune, 1.hours, favorite)))

    /** The cache after a spot was added that the phone did not know: in the catalog, and followed. */
    private fun withAdded(favorite: Boolean = true): SpotPickerResult.DataChanged {
        val added = dune.copy(id = SpotId("harbor-flats"), name = "Harbor Flats")
        val mySpots = listOf(following(nordstrand, 2.hours), following(added, 1.hours, favorite))
        return SpotPickerResult.DataChanged(SpotPickerSnapshotEntity(Cached(CATALOG + added, FETCHED_AT), mySpots))
    }

    @Test
    fun `at the end of onboarding done is offered while a spot is chosen whether anything changed or not`() {
        val opened = SpotPickerState(inputs = SpotPickerInputs(settingUp = true))
        // The rider's spots came back with their account: the same phone after a reinstall.
        val followed =
            reduce(
                SpotPickerResult.DataChanged(snapshot(following(nordstrand, 2.hours))),
                SpotPickerResult.RefreshFinished(null),
                from = opened,
            )
        val none = reduce(SpotPickerResult.Toggled(nordstrand.id), from = followed)
        val fresh = reduce(SpotPickerResult.DataChanged(snapshot()), SpotPickerResult.RefreshFinished(null), from = opened)

        assertFalse(followed.hasChanges)
        assertTrue(followed.showDone)
        assertFalse(none.showDone)
        assertFalse(fresh.showDone)
        assertTrue(reduce(SpotPickerResult.Toggled(dune.id), from = fresh).showDone)
        assertFalse(opened.showDone)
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
