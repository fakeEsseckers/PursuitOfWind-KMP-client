package id.esseckers.pursuitofwind.feature.spots.presentation.viewmodel

import id.esseckers.pursuitofwind.data.model.Cached
import id.esseckers.pursuitofwind.data.model.ForecastChoice
import id.esseckers.pursuitofwind.data.model.Spot
import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.feature.spots.domain.entity.RemovedSpot
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsInputs
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState.Content
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsTab
import id.esseckers.pursuitofwind.feature.spots.presentation.preview.SpotsPreviewData.lakeWeiss
import id.esseckers.pursuitofwind.feature.spots.presentation.preview.SpotsPreviewData.nordstrand
import id.esseckers.pursuitofwind.feature.spots.presentation.preview.SpotsPreviewData.saltLagoon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class SpotsReducerTest {
    private val fetchedAt = Instant.parse("2026-10-24T06:00:00Z")

    private val loaded = reduce(data(nordstrand, saltLagoon), SpotsResult.RefreshFinished(null))

    private fun data(vararg spots: Spot) = SpotsResult.DataChanged(ForecastChoice(cache(*spots), leftOut = emptySet()))

    private fun reduce(
        vararg results: SpotsResult,
        from: SpotsState = SpotsState(),
    ): SpotsState = results.fold(from, SpotsReducer::reduce)

    private fun SpotsState.spot(name: String) = (content as Content.Ready).spots.single { it.name == name }

    private fun cache(vararg spots: Spot) = Cached(spots.toList(), fetchedAt)

    @Test
    fun `a change shows at once and stays until its save ends with the cache read after it`() {
        val id = saltLagoon.id
        val longer = saltLagoon.copy(drive = 175.minutes)
        val edited = reduce(SpotsResult.Edited(id, driveMinutes = 175), from = loaded)
        val stillOld = reduce(data(nordstrand, saltLagoon), from = edited)
        val cachedWhileSaving = reduce(data(nordstrand, longer), from = stillOld)
        val saved = reduce(SpotsResult.SaveFinished(id, cache(nordstrand, longer)), from = cachedWhileSaving)

        assertEquals(175.minutes, edited.spot("Salt Lagoon").drive)
        assertEquals(175.minutes, stillOld.spot("Salt Lagoon").drive)
        assertTrue(stillOld.spot("Salt Lagoon").saving)
        assertTrue(cachedWhileSaving.spot("Salt Lagoon").saving)
        assertEquals(175.minutes, saved.spot("Salt Lagoon").drive)
        assertFalse(saved.spot("Salt Lagoon").saving)
        assertTrue(saved.inputs.edits.isEmpty())
        assertTrue(saved.inputs.saving.isEmpty())
    }

    @Test
    fun `a change back to the cached value never shows the value of an earlier save on its way`() {
        val id = saltLagoon.id
        val back =
            reduce(
                SpotsResult.Edited(id, driveMinutes = 175),
                SpotsResult.Edited(id, driveMinutes = 160),
                // Another change makes the cache emit, still with the old drive.
                data(nordstrand.copy(drive = 135.minutes), saltLagoon),
                from = loaded,
            )
        val earlierSaved = reduce(data(nordstrand, saltLagoon.copy(drive = 175.minutes)), from = back)
        val done = reduce(SpotsResult.SaveFinished(id, cache(nordstrand, saltLagoon)), from = earlierSaved)

        assertEquals(160.minutes, back.spot("Salt Lagoon").drive)
        assertTrue(back.spot("Salt Lagoon").saving)
        assertEquals(160.minutes, earlierSaved.spot("Salt Lagoon").drive)
        assertEquals(160.minutes, done.spot("Salt Lagoon").drive)
        assertFalse(done.spot("Salt Lagoon").saving)
    }

    @Test
    fun `a failed save shows the spot as cached again`() {
        val failed =
            reduce(SpotsResult.Edited(nordstrand.id, driveMinutes = 135), SpotsResult.SaveFailed(nordstrand.id), from = loaded)

        assertEquals(nordstrand.drive, failed.spot("Nordstrand Bay").drive)
        assertFalse(failed.spot("Nordstrand Bay").saving)
        assertTrue(failed.inputs.saving.isEmpty())
    }

    @Test
    fun `a removed spot drops its change and stays hidden until its removal ends`() {
        val id = nordstrand.id
        val removing = reduce(SpotsResult.Edited(id, driveMinutes = 135), SpotsResult.RemoveStarted(id), from = loaded)
        // The save that was running ends first and writes the spot once more.
        val saveEnded = reduce(SpotsResult.SaveFinished(id, cache(nordstrand.copy(drive = 135.minutes), saltLagoon)), from = removing)
        val removed = reduce(SpotsResult.RemoveFinished(id, cache(saltLagoon)), from = saveEnded)

        assertTrue(removing.inputs.edits.isEmpty())
        assertEquals(listOf("Salt Lagoon"), (saveEnded.content as Content.Ready).spots.map { it.name })
        assertEquals(listOf("Salt Lagoon"), (removed.content as Content.Ready).spots.map { it.name })
        assertTrue(removed.inputs.removing.isEmpty())
        assertTrue(removed.inputs.saving.isEmpty())
    }

    @Test
    fun `coming to the tab with no spot in the forecast shows all of them and leaving the last one out does not`() {
        val none = SpotsResult.DataChanged(ForecastChoice(cache(nordstrand), leftOut = setOf(nordstrand.id)))

        assertEquals(SpotsTab.ALL, reduce(SpotsResult.Arrived, none).tab)
        // The list from before the first fetch says nothing yet.
        assertEquals(SpotsTab.ALL, reduce(SpotsResult.Arrived, data(), none).tab)
        assertEquals(SpotsTab.IN_FORECAST, reduce(SpotsResult.Arrived, data(nordstrand), none).tab)
    }

    @Test
    fun `turning to a tab and asking about a removal keep what the tab knows`() {
        val asked = reduce(SpotsResult.TabShown(SpotsTab.ALL), SpotsResult.RemovalAsked(nordstrand.id), from = loaded)
        val kept = reduce(SpotsResult.RemovalAsked(null), from = asked)
        val removing = reduce(SpotsResult.RemoveStarted(nordstrand.id), from = asked)

        assertEquals("Nordstrand Bay", asked.removal?.name)
        assertEquals(loaded.inputs.copy(tab = SpotsTab.ALL), kept.inputs)
        assertEquals(null, removing.removal)
        assertEquals(null, removing.inputs.confirming)
    }

    @Test
    fun `a removal that ends while the tab is not watching the cache leaves nothing behind`() {
        // No cache emission reaches the tab between the start and the end of the removal.
        val ended =
            reduce(SpotsResult.RemoveStarted(nordstrand.id), SpotsResult.RemoveFinished(nordstrand.id, cache(saltLagoon)), from = loaded)
        // Meanwhile the map changes Salt Lagoon and adds a spot.
        val picked = reduce(data(lakeWeiss.copy(drive = 60.minutes), saltLagoon.copy(drive = 150.minutes)), from = ended)

        assertEquals(SpotsInputs(cached = ended.inputs.cached, refresh = ended.inputs.refresh), ended.inputs)
        assertEquals(listOf(60.minutes, 150.minutes), (picked.content as Content.Ready).spots.map { it.drive })
    }

    @Test
    fun `a removed spot stays hidden until its removal ends`() {
        val removing = reduce(SpotsResult.RemoveStarted(nordstrand.id), from = loaded)
        // A refresh that was already running writes the spot once more.
        val refreshed = reduce(data(nordstrand, saltLagoon), from = removing)
        val removed = reduce(SpotsResult.RemoveFinished(nordstrand.id, cache(saltLagoon)), from = refreshed)

        assertEquals(listOf("Salt Lagoon"), (refreshed.content as Content.Ready).spots.map { it.name })
        assertEquals(listOf("Salt Lagoon"), (removed.content as Content.Ready).spots.map { it.name })
        assertTrue(removed.inputs.removing.isEmpty())
    }

    @Test
    fun `a spot that cannot be removed comes back`() {
        val failed = reduce(SpotsResult.RemoveStarted(nordstrand.id), SpotsResult.RemoveFailed(nordstrand.id), from = loaded)

        assertEquals(listOf("Nordstrand Bay", "Salt Lagoon"), (failed.content as Content.Ready).spots.map { it.name })
    }

    @Test
    fun `a spot comes back at once after undo and the one added in its place takes over`() {
        val again = nordstrand.copy(id = SpotId("spt_0002"))
        val restoring = reduce(data(saltLagoon), SpotsResult.RestoreStarted(RemovedSpot(nordstrand, inForecast = true)), from = loaded)
        // The cache can show the new spot before the restore says it ended: never both.
        val cached = reduce(data(again, saltLagoon), from = restoring)
        val restored = reduce(SpotsResult.RestoreFinished(nordstrand.id, cache(again, saltLagoon)), from = cached)

        assertTrue(restoring.spot("Nordstrand Bay").restoring)
        assertEquals(again.id, cached.spot("Nordstrand Bay").id)
        assertEquals(again.id, restored.spot("Nordstrand Bay").id)
        assertFalse(restored.spot("Nordstrand Bay").restoring)
        assertTrue(restored.inputs.restoring.isEmpty())
    }

    @Test
    fun `a spot that cannot be added again goes away again`() {
        val failed =
            reduce(
                data(saltLagoon),
                SpotsResult.RestoreStarted(RemovedSpot(nordstrand, inForecast = true)),
                SpotsResult.RestoreFailed(nordstrand.id),
                from = loaded,
            )

        assertEquals(listOf("Salt Lagoon"), (failed.content as Content.Ready).spots.map { it.name })
        assertTrue(failed.inputs.restoring.isEmpty())
    }

    @Test
    fun `a list the rider chose while the spots were being read stays`() {
        val none = SpotsResult.DataChanged(ForecastChoice(cache(nordstrand), leftOut = setOf(nordstrand.id)))

        assertEquals(SpotsTab.IN_FORECAST, reduce(SpotsResult.Arrived, SpotsResult.TabShown(SpotsTab.IN_FORECAST), none).tab)
    }

    @Test
    fun `equal content keeps its instance so unchanged cards skip recomposition`() {
        val refreshing = reduce(SpotsResult.RefreshStarted(byRider = true), from = loaded)

        assertSame(loaded.content, refreshing.content)
        assertTrue(refreshing.isRefreshing)
        assertEquals(160.minutes, refreshing.spot("Salt Lagoon").drive)
    }

    @Test
    fun `a refresh shows only when the rider pulled for it and until it ends`() {
        val silent = reduce(SpotsResult.RefreshStarted(byRider = false), from = loaded)
        val joined = reduce(SpotsResult.RefreshStarted(byRider = true), from = silent)
        val ended = reduce(SpotsResult.RefreshFinished(error = null), from = joined)

        assertEquals(listOf(false, true, false), listOf(silent, joined, ended).map { it.isRefreshing })
        assertFalse(reduce(SpotsResult.RefreshStarted(byRider = false), from = ended).isRefreshing)
    }
}
