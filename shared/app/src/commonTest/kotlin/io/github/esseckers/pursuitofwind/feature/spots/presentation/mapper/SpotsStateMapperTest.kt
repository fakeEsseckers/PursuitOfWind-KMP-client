package io.github.esseckers.pursuitofwind.feature.spots.presentation.mapper

import io.github.esseckers.pursuitofwind.core.refresh.RefreshNotice
import io.github.esseckers.pursuitofwind.core.refresh.RefreshStatus
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.error_network
import io.github.esseckers.pursuitofwind.core.ui.SPOT_DRIVE_STEPS
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.Cached
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsInputs
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState.Content
import io.github.esseckers.pursuitofwind.feature.spots.presentation.preview.SpotsPreviewData.lakeWeiss
import io.github.esseckers.pursuitofwind.feature.spots.presentation.preview.SpotsPreviewData.nordstrand
import io.github.esseckers.pursuitofwind.feature.spots.presentation.preview.SpotsPreviewData.saltLagoon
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
        assertTrue(spots.none { it.saving })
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
        val edited = inputs(nordstrand, saltLagoon).copy(edits = mapOf(saltLagoon.id to 90))
        val removing = inputs(nordstrand, saltLagoon).copy(removing = setOf(nordstrand.id))

        val salt = edited.spots().single { it.name == "Salt Lagoon" }
        assertEquals(90.minutes, salt.drive)
        assertTrue(salt.saving)
        assertEquals(listOf("Salt Lagoon"), removing.spots().map { it.name })
    }

    @Test
    fun `a spot coming back after undo shows at once in its place as it was and cannot change until it is added`() {
        val spots = inputs(lakeWeiss, saltLagoon).copy(restoring = mapOf(nordstrand.id to nordstrand)).spots()

        assertEquals(listOf("Lake Weiss", "Nordstrand Bay", "Salt Lagoon"), spots.map { it.name })
        val returning = spots.single { it.id == nordstrand.id }
        assertTrue(returning.restoring)
        assertEquals(2.hours, returning.drive)
        assertFalse(returning.canShorten || returning.canLengthen)
        assertTrue(spots.filter { it.id != nordstrand.id }.none { it.restoring })
    }

    @Test
    fun `once the cache holds the spot added for an undo only that one shows`() {
        val again = saltLagoon.copy(id = SpotId("spt_0002"))
        val spots = inputs(nordstrand, again).copy(restoring = mapOf(saltLagoon.id to saltLagoon)).spots()

        assertEquals(listOf(nordstrand.id, again.id), spots.map { it.id })
        assertTrue(spots.none { it.restoring })
    }

    @Test
    fun `the last spot removed leaves the empty state at once`() {
        assertEquals(Content.Empty, SpotsStateMapper.map(inputs(nordstrand).copy(removing = setOf(nordstrand.id))).content)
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
    fun `add a spot floats everywhere except over the empty list that offers it itself`() {
        val failed = inputs(fetched = false).copy(refresh = RefreshStatus(finished = true, error = AppError.Network))

        assertTrue(SpotsStateMapper.map(inputs(nordstrand)).showsAddSpot)
        assertTrue(SpotsStateMapper.map(failed).showsAddSpot)
        assertFalse(SpotsStateMapper.map(inputs()).showsAddSpot)
    }
}
