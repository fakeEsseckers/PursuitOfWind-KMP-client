package io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.mapper

import io.github.esseckers.pursuitofwind.core.map.MapCameraUi
import io.github.esseckers.pursuitofwind.core.refresh.RefreshNotice
import io.github.esseckers.pursuitofwind.core.refresh.RefreshStatus
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.error_network
import io.github.esseckers.pursuitofwind.core.ui.DEFAULT_SPOT_DRIVE_MINUTES
import io.github.esseckers.pursuitofwind.core.ui.SPOT_DRIVE_STEPS
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.Cached
import io.github.esseckers.pursuitofwind.data.model.MySpot
import io.github.esseckers.pursuitofwind.feature.spotpicker.CATALOG
import io.github.esseckers.pursuitofwind.feature.spotpicker.FETCHED_AT
import io.github.esseckers.pursuitofwind.feature.spotpicker.domain.entity.SpotChangeEntity
import io.github.esseckers.pursuitofwind.feature.spotpicker.domain.entity.SpotPickerSnapshotEntity
import io.github.esseckers.pursuitofwind.feature.spotpicker.following
import io.github.esseckers.pursuitofwind.feature.spotpicker.inputs
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.model.SpotChoice
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.model.SpotPickerInputs
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.model.SpotPickerState.Content
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.preview.SpotPickerPreviewData.dune
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.preview.SpotPickerPreviewData.nordstrand
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.preview.SpotPickerPreviewData.saltLagoon
import io.github.esseckers.pursuitofwind.feature.spotpicker.snapshot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class SpotPickerStateMapperTest {
    private val empty = SpotPickerSnapshotEntity(Cached(emptyList(), null), emptyList())

    @Test
    fun `the catalog shows the spots added last first with the followed spots chosen at their drive`() {
        val state = SpotPickerStateMapper.map(inputs(following(nordstrand, 2.hours)))
        val spots = (state.content as Content.Ready).spots

        assertEquals(listOf("Dune Point", "Lake Weiss", "Salt Lagoon", "Nordstrand Bay"), spots.map { it.name })
        assertEquals(listOf(false, false, false, true), spots.map { it.selected })
        assertEquals(2.hours, spots.single { it.selected }.drive)
        assertEquals("54.49360, 8.81310", spots.single { it.selected }.coordinates)
        assertEquals(DEFAULT_SPOT_DRIVE_MINUTES.minutes, spots.first().drive)
        assertEquals(1, state.selectedCount)
        assertFalse(state.hasChanges)
    }

    private fun capped(
        maxDrive: Duration?,
        vararg mySpots: MySpot,
    ) = SpotPickerInputs(snapshot = snapshot(*mySpots).copy(maxDrive = maxDrive))

    @Test
    fun `a rider who drives at most half an hour sees new spots at that drive and followed spots as they are`() {
        val spots = (SpotPickerStateMapper.map(capped(30.minutes, following(nordstrand, 2.hours))).content as Content.Ready).spots

        assertEquals(30.minutes, spots.single { it.id == dune.id }.drive)
        assertEquals(30.minutes, spots.single { it.id == saltLagoon.id }.drive)
        assertEquals(2.hours, spots.single { it.id == nordstrand.id }.drive)
    }

    @Test
    fun `a rider whose longest drive is zero sees new spots at no drive`() {
        val spots = (SpotPickerStateMapper.map(capped(Duration.ZERO)).content as Content.Ready).spots

        assertEquals(listOf(Duration.ZERO), spots.map { it.drive }.distinct())
    }

    @Test
    fun `a rider who drives more than an hour or has no profile yet gets the usual drive`() {
        val long = (SpotPickerStateMapper.map(capped(3.hours)).content as Content.Ready).spots
        val unknown = (SpotPickerStateMapper.map(capped(null)).content as Content.Ready).spots

        assertEquals(listOf(DEFAULT_SPOT_DRIVE_MINUTES.minutes), long.map { it.drive }.distinct())
        assertEquals(listOf(DEFAULT_SPOT_DRIVE_MINUTES.minutes), unknown.map { it.drive }.distinct())
    }

    @Test
    fun `done follows a newly chosen spot at the capped drive and keeps a drive set by hand`() {
        val toggled =
            capped(30.minutes).let {
                it.copy(
                    choices =
                        mapOf(saltLagoon.id to SpotPickerStateMapper.choiceOf(it, saltLagoon.id).copy(selected = true)),
                )
            }
        val byHand = capped(30.minutes).copy(choices = mapOf(dune.id to SpotChoice(selected = true, driveMinutes = 90)))

        assertEquals(listOf(SpotChangeEntity(saltLagoon.id, 30.minutes, favorite = true)), SpotPickerStateMapper.map(toggled).changes)
        assertEquals(listOf(SpotChangeEntity(dune.id, 90.minutes, favorite = true)), SpotPickerStateMapper.map(byHand).changes)
    }

    @Test
    fun `an empty cache loads until the refresh ends and then says why`() {
        val before = SpotPickerStateMapper.map(SpotPickerInputs())
        val waiting = SpotPickerStateMapper.map(SpotPickerInputs(snapshot = empty))
        val refreshing = SpotPickerStateMapper.map(SpotPickerInputs(snapshot = empty, refresh = RefreshStatus(refreshing = true)))
        val failed =
            SpotPickerStateMapper.map(
                SpotPickerInputs(snapshot = empty, refresh = RefreshStatus(finished = true, error = AppError.Network)),
            )
        val none = SpotPickerStateMapper.map(SpotPickerInputs(snapshot = empty, refresh = RefreshStatus(finished = true)))

        assertEquals(Content.Loading, before.content)
        assertEquals(Content.Loading, waiting.content)
        assertEquals(Content.Loading, refreshing.content)
        assertEquals(Content.Error(Res.string.error_network), failed.content)
        assertEquals(Content.Empty, none.content)
    }

    @Test
    fun `cached spots win over a failed refresh with a notice above them`() {
        val offline = SpotPickerStateMapper.map(inputs().copy(refresh = RefreshStatus(finished = true, error = AppError.Network)))
        val failed = SpotPickerStateMapper.map(inputs().copy(refresh = RefreshStatus(finished = true, error = AppError.Server(503))))
        val retrying = SpotPickerStateMapper.map(inputs().copy(refresh = RefreshStatus(refreshing = true, error = AppError.Network)))

        assertIs<Content.Ready>(offline.content)
        assertEquals(RefreshNotice.OFFLINE, offline.notice)
        assertEquals(RefreshNotice.REFRESH_FAILED, failed.notice)
        assertEquals(null, retrying.notice)
    }

    @Test
    fun `done follows a newly chosen spot as a favorite at its drive`() {
        val chosen = inputs().copy(choices = mapOf(saltLagoon.id to SpotChoice(selected = true, driveMinutes = 90)))

        assertEquals(listOf(SpotChangeEntity(saltLagoon.id, 90.minutes, favorite = true)), SpotPickerStateMapper.map(chosen).changes)
        assertTrue(SpotPickerStateMapper.map(chosen).hasChanges)
    }

    @Test
    fun `a favorite that is no longer chosen stays followed but not as a favorite`() {
        val unchosen = inputs(following(nordstrand, 2.hours)).copy(choices = mapOf(nordstrand.id to SpotChoice(false, 120)))

        assertEquals(listOf(SpotChangeEntity(nordstrand.id, 2.hours, favorite = false)), SpotPickerStateMapper.map(unchosen).changes)
    }

    @Test
    fun `choices that match how a spot is followed and unchosen spots save nothing`() {
        val same = inputs(following(nordstrand, 2.hours)).copy(choices = mapOf(nordstrand.id to SpotChoice(true, 120)))
        val driveOfUnchosen = inputs().copy(choices = mapOf(dune.id to SpotChoice(false, 30)))

        assertEquals(emptyList(), SpotPickerStateMapper.map(same).changes)
        assertEquals(emptyList(), SpotPickerStateMapper.map(driveOfUnchosen).changes)
    }

    @Test
    fun `changes come in the order of the list whatever order they were made in`() {
        val chosen =
            inputs(following(nordstrand, 2.hours)).copy(
                choices =
                    linkedMapOf(
                        saltLagoon.id to SpotChoice(true, 60),
                        nordstrand.id to SpotChoice(true, 150),
                        dune.id to SpotChoice(true, 45),
                    ),
            )

        assertEquals(listOf(dune.id, saltLagoon.id, nordstrand.id), SpotPickerStateMapper.map(chosen).changes.map { it.spotId })
    }

    @Test
    fun `spots added at the same moment go by name`() {
        val added = nordstrand.createdAt
        val twins = listOf(saltLagoon.copy(createdAt = added), dune.copy(createdAt = added), nordstrand)
        val state = SpotPickerStateMapper.map(SpotPickerInputs(snapshot = SpotPickerSnapshotEntity(Cached(twins, FETCHED_AT), emptyList())))

        assertEquals(listOf("Dune Point", "Nordstrand Bay", "Salt Lagoon"), (state.content as Content.Ready).spots.map { it.name })
    }

    @Test
    fun `the drive steps stop at zero and at the longest drive`() {
        val bounds =
            inputs().copy(
                choices = mapOf(dune.id to SpotChoice(true, 0), saltLagoon.id to SpotChoice(true, SPOT_DRIVE_STEPS.max)),
            )
        val spots = (SpotPickerStateMapper.map(bounds).content as Content.Ready).spots

        assertFalse(spots.single { it.id == dune.id }.canShorten)
        assertFalse(spots.single { it.id == saltLagoon.id }.canLengthen)
        assertTrue(spots.single { it.id == dune.id }.canLengthen)
    }

    @Test
    fun `the map shows every spot with the chosen ones standing out and opens where all are in sight`() {
        val state = SpotPickerStateMapper.map(inputs(following(nordstrand, 2.hours)))
        val map = assertNotNull(state.map)

        assertEquals(CATALOG.map { it.id }.toSet(), map.markers.map { it.id }.toSet())
        assertEquals(listOf(nordstrand.id), map.markers.filter { it.followed }.map { it.id })
        assertEquals(nordstrand.location, map.markers.single { it.id == nordstrand.id }.location)
        val allInSight = MapCameraUi.showing(CATALOG.map { it.location })
        assertEquals(allInSight.center to allInSight.zoom, map.start.center to map.start.zoom)
        assertEquals(allInSight.fit.toSet(), map.start.fit.toSet())
        assertTrue(map.markers.none { it.selected })
        assertNull(state.mapSpot)
    }

    @Test
    fun `a spot picked on the map shows under it as in the list and stands out most`() {
        val state = SpotPickerStateMapper.map(inputs(following(nordstrand, 2.hours)).copy(mapSpot = dune.id))

        assertEquals((state.content as Content.Ready).spots.single { it.id == dune.id }, state.mapSpot)
        assertEquals(listOf(dune.id), assertNotNull(state.map).markers.filter { it.selected }.map { it.id })
    }

    @Test
    fun `a spot picked on the map that leaves the catalog leaves the panel to the hint`() {
        val gone = SpotPickerSnapshotEntity(Cached(CATALOG - dune, FETCHED_AT), emptyList())
        val state = SpotPickerStateMapper.map(inputs().copy(snapshot = gone, mapSpot = dune.id))

        assertNull(state.mapSpot)
        assertTrue(assertNotNull(state.map).markers.none { it.selected })
    }

    @Test
    fun `there is no map until there is a catalog`() {
        assertNull(SpotPickerStateMapper.map(SpotPickerInputs()).map)
        assertNull(SpotPickerStateMapper.map(SpotPickerInputs(snapshot = empty, refresh = RefreshStatus(finished = true))).map)
    }
}
