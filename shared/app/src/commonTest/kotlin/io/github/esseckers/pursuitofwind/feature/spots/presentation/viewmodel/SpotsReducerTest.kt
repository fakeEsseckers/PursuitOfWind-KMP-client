package io.github.esseckers.pursuitofwind.feature.spots.presentation.viewmodel

import io.github.esseckers.pursuitofwind.data.model.Cached
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsInputs
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState.Content
import io.github.esseckers.pursuitofwind.feature.spots.presentation.preview.SpotsPreviewData.lakeWeiss
import io.github.esseckers.pursuitofwind.feature.spots.presentation.preview.SpotsPreviewData.nordstrand
import io.github.esseckers.pursuitofwind.feature.spots.presentation.preview.SpotsPreviewData.saltLagoon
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

    private fun data(vararg spots: Spot) = SpotsResult.DataChanged(cache(*spots))

    private fun reduce(
        vararg results: SpotsResult,
        from: SpotsState = SpotsState(),
    ): SpotsState = results.fold(from, SpotsReducer::reduce)

    private fun SpotsState.spot(name: String) = (content as Content.Ready).spots.single { it.name == name }

    private fun cache(vararg spots: Spot) = Cached(spots.toList(), fetchedAt)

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
        val restoring = reduce(data(saltLagoon), SpotsResult.RestoreStarted(nordstrand), from = loaded)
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
            reduce(data(saltLagoon), SpotsResult.RestoreStarted(nordstrand), SpotsResult.RestoreFailed(nordstrand.id), from = loaded)

        assertEquals(listOf("Salt Lagoon"), (failed.content as Content.Ready).spots.map { it.name })
        assertTrue(failed.inputs.restoring.isEmpty())
    }

    @Test
    fun `equal content keeps its instance so unchanged cards skip recomposition`() {
        val refreshing = reduce(SpotsResult.RefreshStarted, from = loaded)

        assertSame(loaded.content, refreshing.content)
        assertTrue(refreshing.isRefreshing)
        assertEquals(160.minutes, refreshing.spot("Salt Lagoon").drive)
    }
}
