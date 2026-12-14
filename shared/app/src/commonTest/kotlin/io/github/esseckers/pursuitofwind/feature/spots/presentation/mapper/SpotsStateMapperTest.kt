package io.github.esseckers.pursuitofwind.feature.spots.presentation.mapper

import io.github.esseckers.pursuitofwind.core.map.CatalogView
import io.github.esseckers.pursuitofwind.core.refresh.RefreshNotice
import io.github.esseckers.pursuitofwind.core.refresh.RefreshStatus
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.error_network
import io.github.esseckers.pursuitofwind.core.ui.SPOT_DRIVE_STEPS
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.Cached
import io.github.esseckers.pursuitofwind.data.model.MySpot
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.RemovedSpot
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotEdit
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsInputs
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState.Content
import io.github.esseckers.pursuitofwind.feature.spots.presentation.preview.SpotsPreviewData.RIDER
import io.github.esseckers.pursuitofwind.feature.spots.presentation.preview.SpotsPreviewData.dunePoint
import io.github.esseckers.pursuitofwind.feature.spots.presentation.preview.SpotsPreviewData.lakeWeiss
import io.github.esseckers.pursuitofwind.feature.spots.presentation.preview.SpotsPreviewData.nordstrand
import io.github.esseckers.pursuitofwind.feature.spots.presentation.preview.SpotsPreviewData.saltLagoon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class SpotsStateMapperTest {
    private val fetchedAt = Instant.parse("2026-10-24T06:00:00Z")

    private fun inputs(
        vararg spots: MySpot,
        fetched: Boolean = true,
    ) = SpotsInputs(cached = Cached(spots.toList(), if (fetched) fetchedAt else null))

    private fun SpotsInputs.spots() = (SpotsStateMapper.map(this).content as Content.Ready).spots

    @Test
    fun `followed spots show as cached with their favorite flag and drive`() {
        val spots = inputs(lakeWeiss, nordstrand, saltLagoon).spots()

        assertEquals(listOf("Lake Weiss", "Nordstrand Bay", "Salt Lagoon"), spots.map { it.name })
        assertEquals(listOf(true, true, false), spots.map { it.favorite })
        assertEquals(listOf(45.minutes, 2.hours, 160.minutes), spots.map { it.drive })
        assertTrue(spots.none { it.saving })
    }

    @Test
    fun `the spots the rider added are theirs to change`() {
        val signedIn = inputs(lakeWeiss, nordstrand, saltLagoon).copy(riderId = RIDER).spots()
        val signedOut = inputs(lakeWeiss, nordstrand, saltLagoon).spots()

        assertEquals(listOf(true, false, false), signedIn.map { it.mine })
        assertTrue(signedOut.none { it.mine })
    }

    @Test
    fun `nothing cached loads until the first refresh ends and then says why`() {
        assertEquals(Content.Loading, SpotsStateMapper.map(SpotsInputs()).content)
        assertEquals(Content.Loading, SpotsStateMapper.map(inputs(fetched = false)).content)
        assertEquals(
            Content.Error(Res.string.error_network),
            SpotsStateMapper.map(inputs(fetched = false).copy(refresh = RefreshStatus(finished = true, error = AppError.Network))).content,
        )
        assertEquals(Content.Empty, SpotsStateMapper.map(inputs(fetched = false).copy(refresh = RefreshStatus(finished = true))).content)
        assertEquals(Content.Empty, SpotsStateMapper.map(inputs()).content)
    }

    @Test
    fun `cached spots win over a failed refresh with a notice above them`() {
        val offline = SpotsStateMapper.map(inputs(nordstrand).copy(refresh = RefreshStatus(finished = true, error = AppError.Network)))
        val failed = SpotsStateMapper.map(inputs(nordstrand).copy(refresh = RefreshStatus(finished = true, error = AppError.Server(503))))

        assertIs<Content.Ready>(offline.content)
        assertEquals(RefreshNotice.OFFLINE, offline.notice)
        assertEquals(RefreshNotice.REFRESH_FAILED, failed.notice)
    }

    @Test
    fun `an edit shows on top of the cache as saving and a removed spot is hidden`() {
        val edited = inputs(nordstrand, saltLagoon).copy(edits = mapOf(saltLagoon.spot.id to SpotEdit(90, favorite = true)))
        val removing = inputs(nordstrand, saltLagoon).copy(removing = setOf(nordstrand.spot.id))

        val salt = edited.spots().single { it.name == "Salt Lagoon" }
        assertEquals(90.minutes, salt.drive)
        assertTrue(salt.favorite)
        assertTrue(salt.saving)
        assertEquals(listOf("Salt Lagoon"), removing.spots().map { it.name })
    }

    @Test
    fun `a spot coming back after undo shows at once in its place as it was and cannot change until it is followed`() {
        val back = RemovedSpot(nordstrand.spot.id, "Nordstrand Bay", 2.hours, favorite = true)
        val spots = inputs(lakeWeiss, saltLagoon).copy(restoring = mapOf(back.id to back)).spots()

        assertEquals(listOf("Lake Weiss", "Nordstrand Bay", "Salt Lagoon"), spots.map { it.name })
        val returning = spots.single { it.id == back.id }
        assertTrue(returning.restoring)
        assertTrue(returning.favorite)
        assertEquals(2.hours, returning.drive)
        assertFalse(returning.canShorten || returning.canLengthen)
        assertTrue(spots.filter { it.id != back.id }.none { it.restoring })
    }

    @Test
    fun `a spot followed again meanwhile shows as cached while its undo runs`() {
        val back = RemovedSpot(saltLagoon.spot.id, "Salt Lagoon", 3.hours, favorite = true)
        val spots = inputs(nordstrand, saltLagoon).copy(restoring = mapOf(back.id to back)).spots()

        assertEquals(listOf("Nordstrand Bay", "Salt Lagoon"), spots.map { it.name })
        assertEquals(160.minutes, spots.single { it.id == back.id }.drive)
        assertTrue(spots.single { it.id == back.id }.restoring)
    }

    @Test
    fun `the last spot removed leaves the empty state at once`() {
        assertEquals(Content.Empty, SpotsStateMapper.map(inputs(nordstrand).copy(removing = setOf(nordstrand.spot.id))).content)
    }

    @Test
    fun `the plus button stops at a day trip and minus at zero but a longer drive can still step down`() {
        val bounds =
            inputs(nordstrand, saltLagoon, lakeWeiss)
                .copy(
                    edits =
                        mapOf(
                            nordstrand.spot.id to SpotEdit(0, true),
                            saltLagoon.spot.id to SpotEdit(SPOT_DRIVE_STEPS.max, true),
                            lakeWeiss.spot.id to SpotEdit(900, true),
                        ),
                ).spots()
                .associateBy { it.name }

        assertFalse(bounds.getValue("Nordstrand Bay").canShorten)
        assertFalse(bounds.getValue("Salt Lagoon").canLengthen)
        assertTrue(bounds.getValue("Lake Weiss").canShorten)
        assertFalse(bounds.getValue("Lake Weiss").canLengthen)
    }

    @Test
    fun `the map shows every spot of the catalog and the followed ones stand out`() {
        val catalog = listOf(lakeWeiss.spot, nordstrand.spot, saltLagoon.spot, dunePoint)
        val state = SpotsStateMapper.map(inputs(lakeWeiss, nordstrand).copy(catalog = catalog))

        val markers = state.map!!.markers
        assertEquals(listOf("Lake Weiss", "Nordstrand Bay", "Salt Lagoon", "Dune Point"), markers.map { it.name })
        assertEquals(listOf(true, true, false, false), markers.map { it.followed })
        assertTrue(markers.none { it.selected })
        assertEquals(CatalogView.MAP, state.view)
    }

    @Test
    fun `a spot being removed stops standing out and one coming back stands out at once`() {
        val catalog = listOf(lakeWeiss.spot, nordstrand.spot, saltLagoon.spot)
        val removing = SpotsStateMapper.map(inputs(lakeWeiss, nordstrand).copy(catalog = catalog, removing = setOf(nordstrand.spot.id)))
        val restoring =
            SpotsStateMapper.map(
                inputs(lakeWeiss).copy(
                    catalog = catalog,
                    restoring = mapOf(nordstrand.spot.id to RemovedSpot(nordstrand.spot.id, "Nordstrand Bay", 2.hours, favorite = true)),
                ),
            )

        assertEquals(listOf(true, false, false), removing.map!!.markers.map { it.followed })
        assertEquals(listOf(true, true, false), restoring.map!!.markers.map { it.followed })
    }

    @Test
    fun `the map waits for the catalog and the list shows once a refresh ended without one`() {
        val waiting = SpotsStateMapper.map(inputs(lakeWeiss))
        val ended = SpotsStateMapper.map(inputs(lakeWeiss).copy(refresh = RefreshStatus(finished = true)))

        assertNull(waiting.map)
        assertEquals(CatalogView.MAP, waiting.view)
        assertTrue(waiting.mapPending)
        assertEquals(CatalogView.LIST, ended.view)
        assertFalse(ended.mapPending)
    }

    @Test
    fun `the view is the one the rider chose unless the base map failed before they chose`() {
        val catalog = listOf(lakeWeiss.spot)
        val chosenList = SpotsStateMapper.map(inputs(lakeWeiss).copy(catalog = catalog, view = CatalogView.LIST, viewChosen = true))
        val fellBack = SpotsStateMapper.map(inputs(lakeWeiss).copy(catalog = catalog, baseMapFailed = true, listFallback = true))
        val keptMap = SpotsStateMapper.map(inputs(lakeWeiss).copy(catalog = catalog, baseMapFailed = true, viewChosen = true))

        assertEquals(CatalogView.LIST, chosenList.view)
        assertEquals(CatalogView.LIST, fellBack.view)
        assertTrue(fellBack.baseMapFailed)
        assertEquals(CatalogView.MAP, keptMap.view)
        assertTrue(keptMap.baseMapFailed)
    }

    @Test
    fun `the switch is offered once the followed spots are known with none too and not before`() {
        assertTrue(SpotsStateMapper.map(inputs(lakeWeiss)).showSwitch)
        assertTrue(SpotsStateMapper.map(inputs()).showSwitch)
        assertFalse(SpotsStateMapper.map(SpotsInputs()).showSwitch)
        assertFalse(SpotsStateMapper.map(inputs(fetched = false)).showSwitch)
    }

    @Test
    fun `a rider with no spot gets the catalog on the map first and the empty list behind the switch`() {
        val catalog = listOf(lakeWeiss.spot, dunePoint)
        val onMap = SpotsStateMapper.map(inputs().copy(catalog = catalog))
        val list = SpotsStateMapper.map(inputs().copy(catalog = catalog, view = CatalogView.LIST, viewChosen = true))

        assertEquals(Content.Empty, onMap.content)
        assertTrue(onMap.showsMap)
        assertEquals(listOf(false, false), onMap.map!!.markers.map { it.followed })
        assertEquals(Content.Empty, list.content)
        assertFalse(list.showsMap)
        assertTrue(list.showSwitch)
    }

    @Test
    fun `with no spot the map waits for the catalog then falls back to the list and says when it is not current`() {
        val catalog = listOf(dunePoint)
        val waiting = SpotsStateMapper.map(inputs())
        val ended = SpotsStateMapper.map(inputs().copy(refresh = RefreshStatus(finished = true)))
        val fellBack = SpotsStateMapper.map(inputs().copy(catalog = catalog, baseMapFailed = true, listFallback = true))
        val stale =
            SpotsStateMapper.map(
                inputs().copy(catalog = catalog, refresh = RefreshStatus(finished = true), catalogError = AppError.Network),
            )

        assertTrue(waiting.mapPending)
        assertFalse(waiting.showsMap)
        assertEquals(CatalogView.LIST, ended.view)
        assertEquals(CatalogView.LIST, fellBack.view)
        assertFalse(fellBack.showsMap)
        assertEquals(RefreshNotice.OFFLINE, stale.mapNotice)
        assertNull(stale.notice)
    }

    @Test
    fun `add spots floats everywhere except over the empty list that offers it itself`() {
        val catalog = listOf(dunePoint)
        val list = inputs().copy(catalog = catalog, view = CatalogView.LIST, viewChosen = true)
        val failed = inputs(fetched = false).copy(refresh = RefreshStatus(finished = true, error = AppError.Network))

        assertTrue(SpotsStateMapper.map(inputs().copy(catalog = catalog)).showsAddSpots)
        assertFalse(SpotsStateMapper.map(list).showsAddSpots)
        assertTrue(SpotsStateMapper.map(inputs(lakeWeiss).copy(catalog = catalog)).showsAddSpots)
        assertTrue(SpotsStateMapper.map(list.copy(cached = inputs(lakeWeiss).cached)).showsAddSpots)
        assertTrue(SpotsStateMapper.map(SpotsInputs()).showsAddSpots)
        assertTrue(SpotsStateMapper.map(failed).showsAddSpots)
    }

    @Test
    fun `a map is not showing over an error or while loading`() {
        val catalog = listOf(dunePoint)
        val error =
            SpotsStateMapper.map(
                inputs(fetched = false).copy(catalog = catalog, refresh = RefreshStatus(finished = true, error = AppError.Network)),
            )

        assertIs<Content.Error>(error.content)
        assertFalse(error.showsMap)
        assertFalse(SpotsStateMapper.map(SpotsInputs(catalog = catalog)).showsMap)
    }

    @Test
    fun `a catalog that could not be fetched marks the map and not the list`() {
        val catalog = listOf(lakeWeiss.spot, dunePoint)
        val state =
            SpotsStateMapper.map(
                inputs(lakeWeiss).copy(
                    catalog = catalog,
                    refresh = RefreshStatus(finished = true),
                    catalogError = AppError.Network,
                ),
            )

        assertNull(state.notice)
        assertEquals(RefreshNotice.OFFLINE, state.mapNotice)
    }

    @Test
    fun `followed spots that could not be refreshed mark both the list and the map`() {
        val state = SpotsStateMapper.map(inputs(lakeWeiss).copy(refresh = RefreshStatus(finished = true, error = AppError.Network)))

        assertEquals(RefreshNotice.OFFLINE, state.notice)
        assertEquals(RefreshNotice.OFFLINE, state.mapNotice)
    }

    @Test
    fun `the map model is kept until the catalog or the followed spots change`() {
        val catalog = listOf(lakeWeiss.spot, nordstrand.spot, dunePoint)
        val first = SpotsStateMapper.map(inputs(lakeWeiss).copy(catalog = catalog))
        val edited = SpotsStateMapper.map(first.inputs.copy(edits = mapOf(lakeWeiss.spot.id to SpotEdit(60, true))), previous = first)
        val followedMore = SpotsStateMapper.map(inputs(lakeWeiss, nordstrand).copy(catalog = catalog), previous = first)
        val newCatalog = SpotsStateMapper.map(first.inputs.copy(catalog = catalog + saltLagoon.spot), previous = first)

        assertSame(first.map, edited.map)
        assertNotSame(first.map, followedMore.map)
        assertNotSame(first.map, newCatalog.map)
        assertEquals(4, newCatalog.map!!.markers.size)
    }
}
