package id.esseckers.pursuitofwind.feature.spots.presentation.mapper

import id.esseckers.pursuitofwind.core.map.MapWindUi
import id.esseckers.pursuitofwind.core.refresh.RefreshNotice
import id.esseckers.pursuitofwind.core.refresh.RefreshStatus
import id.esseckers.pursuitofwind.core.resources.Res
import id.esseckers.pursuitofwind.core.resources.error_network
import id.esseckers.pursuitofwind.core.ui.SPOT_DRIVE_STEPS
import id.esseckers.pursuitofwind.data.model.AppError
import id.esseckers.pursuitofwind.data.model.Cached
import id.esseckers.pursuitofwind.data.model.Spot
import id.esseckers.pursuitofwind.data.model.WindUnit
import id.esseckers.pursuitofwind.engine.model.Bearing
import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.engine.model.WindSpeed
import id.esseckers.pursuitofwind.feature.spots.domain.entity.RemovedSpot
import id.esseckers.pursuitofwind.feature.spots.presentation.model.RemovalUi
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsInputs
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState.Content
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsTab
import id.esseckers.pursuitofwind.feature.spots.presentation.preview.SpotsPreviewData.lakeWeiss
import id.esseckers.pursuitofwind.feature.spots.presentation.preview.SpotsPreviewData.nordstrand
import id.esseckers.pursuitofwind.feature.spots.presentation.preview.SpotsPreviewData.saltLagoon
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class SpotsStateMapperTest {
    private val fetchedAt = Instant.parse("2026-10-24T06:00:00Z")

    private fun inputs(
        vararg spots: Spot,
        fetched: Boolean = true,
    ) = SpotsInputs(cached = Cached(spots.toList(), if (fetched) fetchedAt else null))

    private fun SpotsInputs.spots() = (SpotsStateMapper.map(this).content as Content.Ready).spots

    @Test
    fun `the spots show as cached with their drive`() {
        val spots = inputs(lakeWeiss, nordstrand, saltLagoon).spots()

        assertEquals(listOf("Lake Weiss", "Nordstrand Bay", "Salt Lagoon"), spots.map { it.name })
        assertEquals(listOf(45.minutes, 2.hours, 160.minutes), spots.map { it.drive })
        assertTrue(spots.none { it.restoring })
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
        assertEquals(
            Content.Loading,
            SpotsStateMapper
                .map(inputs(fetched = false).copy(refresh = RefreshStatus(finished = true, error = AppError.Network).started()))
                .content,
        )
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
    fun `the first tab lists the spots in the forecast and the second one all of them`() {
        val chosen = inputs(lakeWeiss, nordstrand, saltLagoon).copy(leftOut = setOf(nordstrand.id))

        assertEquals(SpotsTab.IN_FORECAST, SpotsStateMapper.map(chosen).tab)
        assertEquals(listOf("Lake Weiss", "Salt Lagoon"), chosen.spots().map { it.name })
        val all = chosen.copy(tab = SpotsTab.ALL).spots()
        assertEquals(listOf("Lake Weiss" to true, "Nordstrand Bay" to false, "Salt Lagoon" to true), all.map { it.name to it.inForecast })
    }

    @Test
    fun `with every spot left out the first tab says so and the second one still lists them`() {
        val none = inputs(nordstrand).copy(leftOut = setOf(nordstrand.id))

        val state = SpotsStateMapper.map(none)
        assertEquals(Content.NoneInForecast, state.content)
        assertTrue(state.showsTabs && state.showsAddSpot)
        assertIs<Content.Ready>(SpotsStateMapper.map(none.copy(tab = SpotsTab.ALL)).content)
        // No spot at all is another matter: there is nothing to turn between.
        assertFalse(SpotsStateMapper.map(inputs()).showsTabs)
    }

    @Test
    fun `a spot removed from outside the forecast comes back outside it`() {
        val restoring = inputs(saltLagoon).copy(restoring = mapOf(nordstrand.id to RemovedSpot(nordstrand, inForecast = false)))

        assertEquals(listOf("Salt Lagoon"), restoring.spots().map { it.name })
        assertEquals(listOf("Nordstrand Bay", "Salt Lagoon"), restoring.copy(tab = SpotsTab.ALL).spots().map { it.name })
    }

    @Test
    fun `the rider is asked by name about the spot they want to delete`() {
        assertEquals(null, SpotsStateMapper.map(inputs(nordstrand)).removal)
        assertEquals(
            RemovalUi(nordstrand.id, "Nordstrand Bay"),
            SpotsStateMapper.map(inputs(nordstrand).copy(confirming = nordstrand.id)).removal,
        )
    }

    @Test
    fun `the plus button stops at a day trip and minus at zero but a longer drive can still step down`() {
        val bounds =
            inputs(nordstrand, saltLagoon, lakeWeiss)
                .copy(
                    edits =
                        mapOf(
                            nordstrand.id to 0,
                            saltLagoon.id to SPOT_DRIVE_STEPS.max,
                            lakeWeiss.id to 900,
                        ),
                ).spots()
                .associateBy { it.name }

        assertFalse(bounds.getValue("Nordstrand Bay").canShorten)
        assertFalse(bounds.getValue("Salt Lagoon").canLengthen)
        assertTrue(bounds.getValue("Lake Weiss").canShorten)
        assertFalse(bounds.getValue("Lake Weiss").canLengthen)
    }

    @Test
    fun `an edit shows on top of the cache as saving`() {
        val salt =
            inputs(nordstrand, saltLagoon)
                .copy(edits = mapOf(saltLagoon.id to 90))
                .spots()
                .single { it.name == "Salt Lagoon" }

        assertEquals(90.minutes, salt.drive)
        assertTrue(salt.saving)
    }

    @Test
    fun `a spot being removed is hidden`() {
        val removing = inputs(nordstrand, saltLagoon).copy(removing = setOf(nordstrand.id))

        assertEquals(listOf("Salt Lagoon"), removing.spots().map { it.name })
    }

    @Test
    fun `a spot coming back after undo shows at once in its place as it was and cannot change until it is added`() {
        val spots =
            inputs(
                lakeWeiss,
                saltLagoon,
            ).copy(restoring = mapOf(nordstrand.id to RemovedSpot(nordstrand, inForecast = true))).spots()

        assertEquals(listOf("Lake Weiss", "Nordstrand Bay", "Salt Lagoon"), spots.map { it.name })
        val returning = spots.single { it.id == nordstrand.id }
        assertTrue(returning.restoring)
        assertFalse(returning.canShorten || returning.canLengthen)
        assertEquals(2.hours, returning.drive)
        assertTrue(spots.filter { it.id != nordstrand.id }.none { it.restoring })
    }

    @Test
    fun `once the cache holds the spot added for an undo only that one shows`() {
        val again = saltLagoon.copy(id = SpotId("spt_0002"))
        val spots = inputs(nordstrand, again).copy(restoring = mapOf(saltLagoon.id to RemovedSpot(saltLagoon, inForecast = true))).spots()

        assertEquals(listOf(nordstrand.id, again.id), spots.map { it.id })
        assertTrue(spots.none { it.restoring })
    }

    @Test
    fun `the last spot removed leaves the empty state at once`() {
        assertEquals(Content.Empty, SpotsStateMapper.map(inputs(nordstrand).copy(removing = setOf(nordstrand.id))).content)
    }

    @Test
    fun `add a spot floats everywhere except over the empty list that offers it itself`() {
        val failed = inputs(fetched = false).copy(refresh = RefreshStatus(finished = true, error = AppError.Network))

        assertTrue(SpotsStateMapper.map(inputs(nordstrand)).showsAddSpot)
        assertTrue(SpotsStateMapper.map(failed).showsAddSpot)
        assertFalse(SpotsStateMapper.map(inputs()).showsAddSpot)
    }

    @Test
    fun `each spot has its own wind and one without a forecast of this hour has none`() {
        val west = MapWindUi(from = Bearing(270.0), speed = WindSpeed.knots(21.0), unit = WindUnit.KNOTS)

        val spots = inputs(lakeWeiss, nordstrand).copy(winds = mapOf(nordstrand.id to west)).spots()

        assertEquals(listOf(null, west), spots.map { it.wind })
    }
}
