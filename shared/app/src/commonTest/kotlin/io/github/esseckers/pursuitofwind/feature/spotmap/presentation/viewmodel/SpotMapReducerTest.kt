package io.github.esseckers.pursuitofwind.feature.spotmap.presentation.viewmodel

import io.github.esseckers.pursuitofwind.core.map.MapCameraUi
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.error_network
import io.github.esseckers.pursuitofwind.core.ui.Compass
import io.github.esseckers.pursuitofwind.core.ui.Step
import io.github.esseckers.pursuitofwind.core.ui.StepperUi
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.engine.DecisionEngine
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spotmap.domain.entity.SpotMapSnapshotEntity
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.mapper.SpotMapStateMapper
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.PlaceProblem
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.PlaceSource
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapInputs
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapPanel
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapState
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapTitle
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotStep
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.preview.SpotMapPreviewData
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.preview.SpotMapPreviewData.beach
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.preview.SpotMapPreviewData.dune
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.preview.SpotMapPreviewData.nearNordstrand
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.preview.SpotMapPreviewData.nordstrand
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.preview.SpotMapPreviewData.saltLagoon
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.preview.SpotMapPreviewData.westOfBeach
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** The rules of the map: how a spot is added step by step, how it is changed, and what the map and its panel show for that. */
class SpotMapReducerTest {
    private val byCoordinates = SpotMapResult.Placing.SourceChosen(PlaceSource.COORDINATES)
    private val forward = SpotMapResult.Stepping.Forward
    private val back = SpotMapResult.Stepping.Back
    private val move = SpotMapResult.Stepping.MoveStarted

    private fun reduce(
        from: SpotMapState,
        vararg results: SpotMapResult,
    ): SpotMapState = results.fold(from, SpotMapReducer::reduce)

    private fun data(
        spots: List<Spot>,
        maxDrive: Duration? = null,
    ) = SpotMapResult.DataChanged(SpotMapSnapshotEntity(spots, maxDrive))

    private fun opened(
        editing: SpotId? = null,
        showing: SpotId? = null,
    ): SpotMapState = SpotMapStateMapper.map(SpotMapInputs.opened(editing, showing))

    private fun SpotMapState.details(): SpotMapPanel.Details = assertIs<SpotMapPanel.Details>(panel)

    private fun SpotMapState.byText(): SpotMapPanel.PlaceByText = assertIs<SpotMapPanel.PlaceByText>(panel)

    private fun SpotMapState.water(): SpotMapPanel.Water = assertIs<SpotMapPanel.Water>(panel)

    // --- Step 1: where the rider launches, on the map

    @Test
    fun `adding a spot starts with the place on a map that has every spot in sight`() {
        val placing = SpotMapPreviewData.placing
        val map = placing.map!!

        assertEquals(SpotMapTitle.ADD, placing.title)
        assertEquals(SpotStep.PLACE, placing.progress)
        assertEquals(SpotMapPanel.PlaceOnMap(pin = null), placing.panel)
        assertEquals(listOf("dune-point", "nordstrand-bay", "salt-lagoon"), map.markers.map { it.id.value })
        assertEquals(MapCameraUi.showing(listOf(dune, nordstrand, saltLagoon).map { it.location }), map.start)
        // A tap brings a place under the pin: the spots there are only to find one's way.
        assertFalse(map.pickable)
        assertFalse(placing.canGoBack)
    }

    @Test
    fun `the map waits for the spots and opens over the world for a rider without any`() {
        val noSpots = reduce(SpotMapState(), data(emptyList()))

        assertNull(SpotMapPreviewData.loading.map)
        assertEquals(MapCameraUi.WORLD, noSpots.map?.start)
    }

    @Test
    fun `a state that no result has touched is the one the rules make`() {
        assertEquals(opened(), SpotMapState())
    }

    @Test
    fun `the place under the pin is taken and the water is next`() {
        val shoring = SpotMapPreviewData.shoring

        assertEquals(SpotStep.WATER, shoring.progress)
        assertEquals(SpotMapPanel.Water(water = null), shoring.panel)
        assertEquals(beach, shoring.map?.pin)
        assertNull(shoring.map?.water)
        assertNull(shoring.map?.sectors)
        assertTrue(shoring.canGoBack)
    }

    @Test
    fun `placing the spot lets go of the camera's way to the rider`() {
        val locating = SpotMapPreviewData.locating
        val placed = reduce(locating, SpotMapResult.Placing.Placed(beach))

        assertTrue(locating.map!!.position.centering)
        assertFalse(placed.map!!.position.centering)
        assertNull(reduce(SpotMapPreviewData.locationOff, SpotMapResult.Placing.Placed(beach)).locationNotice)
    }

    // --- Step 1 by coordinates

    @Test
    fun `the place in a text shows and leads on to the water`() {
        val found = SpotMapPreviewData.found
        val next = reduce(found, forward)

        assertEquals(SpotMapPanel.PlaceByText(text = "54.4, 8.6", version = 1, found = beach, problem = null), found.panel)
        assertEquals(beach, next.map?.pin)
        assertEquals(MapCameraUi(beach, MapCameraUi.SPOT_ZOOM), next.map?.start)
        assertEquals(SpotMapPanel.Water(water = null), next.panel)
    }

    @Test
    fun `a pasted message becomes one line and the field shows it`() {
        val pasted = reduce(SpotMapPreviewData.typing, SpotMapResult.Placing.Pasted("Sand Spit\n54.6102, 8.3569\n"))

        assertEquals("Sand Spit 54.6102, 8.3569", pasted.byText().text)
        assertEquals(1, pasted.byText().version)
        assertEquals(GeoPoint(54.6102, 8.3569), pasted.byText().found)
    }

    @Test
    fun `typing keeps the field as it is`() {
        val typed = reduce(SpotMapPreviewData.typing, SpotMapResult.Placing.Typed("54.4"), SpotMapResult.Placing.Typed("54.4, 8.6"))

        assertEquals(0, typed.byText().version)
        assertEquals(beach, typed.byText().found)
    }

    @Test
    fun `a text says why there is no place in it only once it is more than a beginning`() {
        fun problem(text: String) = reduce(SpotMapPreviewData.typing, SpotMapResult.Placing.Typed(text)).byText().problem

        assertNull(SpotMapPreviewData.typing.byText().problem)
        assertNull(problem("54.4"))
        assertEquals(PlaceProblem.NO_PLACE, problem("the beach behind the lighthouse"))
        assertEquals(PlaceProblem.LINK_WITHOUT_PLACE, SpotMapPreviewData.linkWithoutPlace.byText().problem)
    }

    @Test
    fun `an empty clipboard says so and keeps the text until the next change`() {
        val empty = reduce(SpotMapPreviewData.found, SpotMapResult.Placing.Pasted(null))
        val blank = reduce(SpotMapPreviewData.typing, SpotMapResult.Placing.Pasted(" \n"))

        assertEquals(PlaceProblem.NOTHING_TO_PASTE, empty.byText().problem)
        assertEquals("54.4, 8.6", empty.byText().text)
        assertEquals(beach, empty.byText().found)
        assertEquals(PlaceProblem.NOTHING_TO_PASTE, blank.byText().problem)
        assertNull(reduce(empty, SpotMapResult.Placing.Typed("54.4, 8.61")).byText().problem)
    }

    @Test
    fun `without a place in the text there is no next step`() {
        assertEquals(SpotMapPreviewData.typing, reduce(SpotMapPreviewData.typing, forward))
        assertEquals(SpotMapPreviewData.linkWithoutPlace, reduce(SpotMapPreviewData.linkWithoutPlace, forward))
        // The map has its own button, which says where the pin stands.
        assertEquals(SpotMapPreviewData.placing, reduce(SpotMapPreviewData.placing, forward))
    }

    @Test
    fun `the place from a text can be moved on the map`() {
        val adjusting = reduce(SpotMapPreviewData.found, SpotMapResult.Placing.Adjusted)

        assertEquals(SpotMapPanel.PlaceOnMap(pin = beach), adjusting.panel)
        assertEquals(MapCameraUi(beach, MapCameraUi.SPOT_ZOOM), adjusting.map?.start)
        // The pin that stands still is the screen's own.
        assertNull(adjusting.map?.pin)
        assertEquals(SpotMapPreviewData.typing, reduce(SpotMapPreviewData.typing, SpotMapResult.Placing.Adjusted))
    }

    @Test
    fun `the text stays while the rider looks at the map`() {
        val there = reduce(SpotMapPreviewData.found, SpotMapResult.Placing.SourceChosen(PlaceSource.MAP))
        val again = reduce(there, byCoordinates)

        assertEquals(SpotMapPanel.PlaceOnMap(pin = null), there.panel)
        assertEquals(SpotMapPreviewData.found.panel, again.panel)
    }

    // --- Step 2: where the water is

    @Test
    fun `a tap on the water turns the arrow towards it and draws the spot's sectors`() {
        val shored = SpotMapPreviewData.shored
        val map = shored.map!!
        val water = map.water!!

        assertTrue(abs(water.degrees - 270.0) < 1.0, "water at ${water.degrees}°")
        assertEquals(DecisionEngine.sectorsFacing(water), map.sectors)
        assertEquals(Compass.W, shored.water().water)
    }

    @Test
    fun `another tap corrects the water`() {
        val corrected = reduce(SpotMapPreviewData.shored, SpotMapResult.Shoring.Tapped(GeoPoint(54.402, 8.60)))

        assertEquals(Compass.N, corrected.water().water)
    }

    @Test
    fun `the water can be said as a side of the world`() {
        for (side in Compass.entries) {
            assertEquals(side, reduce(SpotMapPreviewData.shoring, SpotMapResult.Shoring.SideChosen(side)).water().water)
        }
    }

    @Test
    fun `a tap next to the pin does not say where the water is`() {
        val tooClose = reduce(SpotMapPreviewData.shoring, SpotMapResult.Shoring.Tapped(GeoPoint(beach.latitude + 0.00002, beach.longitude)))

        assertNull(tooClose.water().water)
    }

    @Test
    fun `without the water there is no next step`() {
        assertEquals(SpotMapPreviewData.shoring, reduce(SpotMapPreviewData.shoring, forward))
        assertEquals(SpotStep.NAME, reduce(SpotMapPreviewData.shored, forward).progress)
    }

    @Test
    fun `a pin next to a spot offers that spot before the water`() {
        val nearby = SpotMapPreviewData.nearby
        val tapped =
            reduce(nearby, SpotMapResult.Shoring.Tapped(GeoPoint(54.5027, 8.79)), SpotMapResult.Shoring.SideChosen(Compass.W), forward)

        assertEquals(SpotMapPanel.Nearby("Nordstrand Bay", meters = 300), nearby.panel)
        assertEquals(nearby, tapped)
    }

    @Test
    fun `a new spot can still be added next to one`() {
        val here = reduce(SpotMapPreviewData.nearby, SpotMapResult.Shoring.AddedHere)
        val shored = reduce(here, SpotMapResult.Shoring.Tapped(GeoPoint(54.5027, 8.79)))

        assertNull(here.water().water)
        assertEquals(Compass.W, shored.water().water)
        // The same place again is not asked about again; another one near a spot is.
        assertIs<SpotMapPanel.Water>(reduce(here, back, SpotMapResult.Placing.Placed(nearNordstrand)).panel)
        assertIs<SpotMapPanel.Nearby>(reduce(here, back, SpotMapResult.Placing.Placed(GeoPoint(54.5015, 8.80))).panel)
    }

    @Test
    fun `a spot nearby that arrives while the rider types the name does not take the form away`() {
        val early =
            reduce(opened(), data(emptyList()), SpotMapResult.Placing.Placed(nearNordstrand), SpotMapResult.Shoring.SideChosen(Compass.W))
        val typing = reduce(early, forward, SpotMapResult.Describing.Renamed("Sand Spit"))
        val arrived =
            reduce(
                typing,
                data(
                    SpotMapPreviewData.nearby.inputs.snapshot!!
                        .spots,
                ),
            )

        assertEquals("Sand Spit", arrived.details().name)
        assertTrue(arrived.details().canSave)
        // Back at the water it is asked, and the answer counts.
        val asked = reduce(arrived, back)
        assertIs<SpotMapPanel.Nearby>(asked.panel)
        assertEquals("Sand Spit", reduce(asked, SpotMapResult.Shoring.AddedHere, forward).details().name)
    }

    // --- Step 3: the name and the drive

    @Test
    fun `the last step asks for a name and has the default drive`() {
        val naming = SpotMapPreviewData.naming

        assertEquals(SpotStep.NAME, naming.progress)
        assertEquals("", naming.details().name)
        assertEquals(StepperUi(value = 60, canDecrease = true, canIncrease = true), naming.details().drive)
        assertFalse(naming.details().editing)
        assertFalse(naming.details().canSave)
        assertTrue(SpotMapPreviewData.named.details().canSave)
        assertFalse(reduce(SpotMapPreviewData.named, SpotMapResult.Describing.Renamed("  ")).details().canSave)
    }

    @Test
    fun `a tap on the map does not turn the water while the spot gets its name`() {
        val tapped =
            reduce(
                SpotMapPreviewData.named,
                SpotMapResult.Shoring.Tapped(GeoPoint(54.40, 8.61)),
                SpotMapResult.Placing.Placed(nearNordstrand),
            )

        assertEquals(SpotMapPreviewData.named, tapped)
    }

    @Test
    fun `the drive to a new spot steps a quarter hour`() {
        assertEquals(
            75,
            reduce(SpotMapPreviewData.naming, SpotMapResult.Describing.DriveChanged(Step.UP))
                .details()
                .drive.value,
        )
    }

    @Test
    fun `typing a name keeps the map as it was`() {
        val renamed = reduce(SpotMapPreviewData.named, SpotMapResult.Describing.Renamed("Sand Spit North"))

        assertSame(SpotMapPreviewData.named.map, renamed.map)
    }

    @Test
    fun `the first data caps the default drive at the longest drive of the profile and later data leaves it alone`() {
        fun data(maxDrive: Duration?) = data(listOf(saltLagoon), maxDrive)

        val capped = reduce(SpotMapState(), data(30.minutes))
        val byHand = reduce(capped, SpotMapResult.Describing.DriveChanged(Step.UP), data(3.hours))

        assertEquals(30, capped.inputs.driveMinutes)
        assertEquals(45, byHand.inputs.driveMinutes)
        assertEquals(60, reduce(SpotMapState(), data(3.hours)).inputs.driveMinutes)
        assertEquals(60, reduce(SpotMapState(), data(null)).inputs.driveMinutes)
    }

    @Test
    fun `a profile that arrives with later data caps the default drive unless the rider set it before`() {
        fun data(maxDrive: Duration?) = data(listOf(saltLagoon), maxDrive)

        val late = reduce(SpotMapState(), data(null), data(30.minutes))
        val changedAgain = reduce(late, data(3.hours))
        val setFirst = reduce(SpotMapState(), data(null), SpotMapResult.Describing.DriveChanged(Step.UP), data(30.minutes))

        assertEquals(30, late.inputs.driveMinutes)
        assertEquals(30, changedAgain.inputs.driveMinutes)
        assertEquals(75, setFirst.inputs.driveMinutes)
    }

    // --- Back

    @Test
    fun `back goes through the steps without losing what was said`() {
        val water = reduce(SpotMapPreviewData.named, back)
        val place = reduce(water, back)
        val again = reduce(place, SpotMapResult.Placing.Placed(beach), forward)

        assertEquals(Compass.W, water.water().water)
        assertEquals(SpotMapPanel.PlaceOnMap(pin = beach), place.panel)
        assertNull(place.map?.pin)
        // From the first step, back leaves the map: that is not the reducer's.
        assertFalse(place.canGoBack)
        assertEquals(place, reduce(place, back))
        assertEquals("Sand Spit", again.details().name)
        assertEquals(SpotMapPreviewData.named.map?.water, again.map?.water)
    }

    @Test
    fun `back from the water returns to the text the place came from`() {
        val returned = reduce(SpotMapPreviewData.found, forward, back)

        assertEquals(SpotMapPreviewData.found.panel, returned.panel)
    }

    @Test
    fun `another place keeps the water's direction and the name`() {
        val moved = GeoPoint(54.41, 8.60)
        val state = reduce(SpotMapPreviewData.named, back, back, SpotMapResult.Placing.Placed(moved))

        assertEquals(moved, state.map?.pin)
        assertEquals(SpotMapPreviewData.named.map?.water, state.map?.water)
        assertEquals("Sand Spit", reduce(state, forward).details().name)
    }

    // --- Saving

    @Test
    fun `the spot holds still while it is being saved but its name and drive can still change`() {
        val saving = SpotMapPreviewData.saving
        val pressed =
            reduce(
                saving,
                SpotMapResult.Placing.Placed(GeoPoint(54.41, 8.60)),
                SpotMapResult.Shoring.Tapped(GeoPoint(54.40, 8.61)),
                SpotMapResult.Choosing.Selected(saltLagoon.id),
                back,
                forward,
                move,
            )
        val typed = reduce(saving, SpotMapResult.Describing.Renamed("Sand Spit North"), SpotMapResult.Describing.DriveChanged(Step.UP))
        val retry = reduce(typed, SpotMapResult.Saving.Failed(AppError.Network))

        assertTrue(saving.details().saving)
        assertFalse(saving.details().canSave)
        // Back leaves the map: the save goes on without it.
        assertFalse(saving.canGoBack)
        assertEquals(saving, pressed)
        assertEquals("Sand Spit North", retry.details().name)
        assertEquals(75, retry.details().drive.value)
        assertTrue(retry.details().canSave)
    }

    @Test
    fun `a failed save says why and keeps the spot to try again`() {
        val details = SpotMapPreviewData.saveFailed.details()

        assertEquals(Res.string.error_network, details.error)
        assertFalse(details.saving)
        assertTrue(details.canSave)
        assertEquals("Sand Spit", details.name)
        assertNull(reduce(SpotMapPreviewData.saveFailed, back, forward).details().error)
    }

    // --- A map opened on a spot

    @Test
    fun `a map opened on a spot starts on it with it chosen and the others can be picked`() {
        val showing = SpotMapPreviewData.showing
        val map = showing.map!!
        val picked = reduce(showing, SpotMapResult.Choosing.Selected(dune.id))

        assertEquals(SpotMapTitle.BROWSE, showing.title)
        assertNull(showing.progress)
        assertEquals(MapCameraUi(saltLagoon.location, MapCameraUi.SPOT_ZOOM), map.start)
        assertEquals(listOf(saltLagoon.id), map.markers.filter { it.selected }.map { it.id })
        assertTrue(map.pickable)
        assertNull(map.pin)
        assertEquals(SpotMapPanel.Selected("Salt Lagoon"), showing.panel)
        assertEquals(SpotMapPanel.Selected("Dune Point"), picked.panel)
        assertFalse(showing.canGoBack)
    }

    @Test
    fun `nothing can be placed on a map that shows spots`() {
        val showing = SpotMapPreviewData.showing
        val pressed = reduce(showing, SpotMapResult.Placing.Placed(beach), SpotMapResult.Shoring.Tapped(westOfBeach), forward, back, move)

        assertEquals(showing, pressed)
    }

    @Test
    fun `a map opened on a spot that is gone has nothing to say about it`() {
        val gone = reduce(opened(showing = dune.id), data(listOf(saltLagoon)))

        assertNull(gone.panel)
        assertNull(reduce(gone, SpotMapResult.Choosing.EditStarted).inputs.editing)
    }

    @Test
    fun `changing a spot from the map starts from it as it is and back returns to it`() {
        val editing = reduce(SpotMapPreviewData.showing, SpotMapResult.Choosing.Selected(dune.id), SpotMapResult.Choosing.EditStarted)
        val returned = reduce(editing, SpotMapResult.Describing.DriveChanged(Step.UP), back)
        val again = reduce(returned, SpotMapResult.Choosing.EditStarted)

        assertEquals("Dune Point", editing.details().name)
        assertEquals(SpotMapTitle.CHANGE, editing.title)
        assertTrue(editing.canGoBack)
        assertEquals(SpotMapPanel.Selected("Dune Point"), returned.panel)
        assertEquals(SpotMapTitle.BROWSE, returned.title)
        // A drive moved on a form the rider left does not come along into the next one.
        assertEquals(60, again.details().drive.value)
    }

    // --- Changing a spot

    @Test
    fun `a spot to change opens on its form with everything filled in`() {
        val editing = SpotMapPreviewData.editing
        val details = editing.details()
        val map = editing.map!!

        assertEquals(SpotMapTitle.CHANGE, editing.title)
        assertNull(editing.progress)
        assertFalse(editing.canGoBack)
        assertEquals(MapCameraUi(dune.location, MapCameraUi.SPOT_ZOOM), map.start)
        assertEquals(dune.location, map.pin)
        assertEquals(dune.water, map.water)
        // The spot shows as the pin, not as a marker under it.
        assertTrue(map.markers.none { it.id == dune.id })
        assertFalse(map.pickable)
        assertEquals("Dune Point", details.name)
        assertEquals(StepperUi(value = 60, canDecrease = true, canIncrease = true), details.drive)
        assertTrue(details.editing)
        assertTrue(details.canSave)
        assertEquals(editing, reduce(editing, SpotMapResult.Choosing.Selected(saltLagoon.id), back))
    }

    @Test
    fun `the form waits for the spot it changes`() {
        assertNull(opened(editing = dune.id).panel)
    }

    @Test
    fun `a spot being changed can be moved and its water said again`() {
        val moving = SpotMapPreviewData.moving
        val there = GeoPoint(54.61, 8.70)
        val moved =
            reduce(moving, SpotMapResult.Placing.Placed(there), SpotMapResult.Shoring.Tapped(GeoPoint(54.612, 8.70)), forward)

        assertEquals(SpotMapPanel.PlaceOnMap(pin = dune.location), moving.panel)
        assertNull(moving.progress)
        assertEquals(there, moved.map?.pin)
        assertEquals("Dune Point", moved.details().name)
        assertTrue(moved.details().canSave)
    }

    @Test
    fun `back out of a move leaves the spot where it was`() {
        val moving = SpotMapPreviewData.moving
        val halfway = reduce(moving, SpotMapResult.Placing.Placed(beach), SpotMapResult.Shoring.Tapped(westOfBeach), back)

        assertTrue(halfway.canGoBack)
        assertEquals(SpotMapPreviewData.editing.map, reduce(halfway, back).map)
        assertEquals(SpotMapPreviewData.editing.panel, reduce(moving, back).panel)
    }

    @Test
    fun `back from the form after a move goes through the move and not out of the map`() {
        val moved =
            reduce(
                SpotMapPreviewData.moving,
                SpotMapResult.Placing.Placed(beach),
                SpotMapResult.Shoring.Tapped(westOfBeach),
                forward,
                SpotMapResult.Describing.Renamed("New Point"),
            )
        val water = reduce(moved, back)
        val place = reduce(water, back)
        val form = reduce(place, back)

        assertTrue(moved.canGoBack)
        assertEquals(beach, water.map?.pin)
        assertEquals(Compass.W, water.water().water)
        assertEquals(SpotMapPanel.PlaceOnMap(pin = beach), place.panel)
        // Out of the move the spot stands where it stood; the name is no part of the move.
        assertEquals(dune.location, form.map?.pin)
        assertEquals("New Point", form.details().name)
        assertFalse(form.canGoBack)
        // Another move from a moved spot leads back to the same place.
        assertEquals(dune.location, reduce(moved, move, back).map?.pin)
    }

    @Test
    fun `what was typed for one spot is not offered for the next`() {
        val typed =
            reduce(
                SpotMapPreviewData.showing,
                SpotMapResult.Choosing.Selected(dune.id),
                SpotMapResult.Choosing.EditStarted,
                move,
                byCoordinates,
                SpotMapResult.Placing.Typed("54.4, 8.6"),
            )
        val other =
            reduce(
                typed,
                back,
                back,
                SpotMapResult.Choosing.Selected(saltLagoon.id),
                SpotMapResult.Choosing.EditStarted,
                move,
                byCoordinates,
            )

        assertEquals(beach, typed.byText().found)
        assertEquals("", other.byText().text)
        assertNull(other.byText().found)
    }

    @Test
    fun `a spot moved next to another is not asked about`() {
        val moved = reduce(SpotMapPreviewData.moving, SpotMapResult.Placing.Placed(nearNordstrand))

        assertIs<SpotMapPanel.Water>(moved.panel)
    }

    @Test
    fun `the form that changes a spot follows the stored drive until the rider moves it`() {
        fun stored(drive: Duration) = data(listOf(dune.copy(drive = drive), nordstrand, saltLagoon), maxDrive = 30.minutes)
        val opened = reduce(opened(editing = dune.id), stored(90.minutes))
        // As a change made on another phone that arrives while the form is open.
        val savedElsewhere = reduce(opened, stored(2.hours))
        val moved = reduce(savedElsewhere, SpotMapResult.Describing.DriveChanged(Step.UP))
        val later = reduce(moved, stored(1.hours))

        assertEquals(90, opened.details().drive.value)
        assertEquals(120, savedElsewhere.details().drive.value)
        assertEquals(135, moved.details().drive.value)
        assertEquals(135, later.details().drive.value)
    }

    // --- The base map

    @Test
    fun `a base map that did not load says so until another attempt`() {
        val failed = SpotMapPreviewData.offline
        val retried = reduce(failed, SpotMapResult.BaseMap.Retried)
        val loaded = reduce(retried, SpotMapResult.BaseMap.Loaded(loaded = true))

        assertTrue(failed.baseMapFailed)
        assertEquals(0, failed.map?.attempt)
        assertFalse(retried.baseMapFailed)
        assertEquals(1, retried.map?.attempt)
        assertFalse(loaded.baseMapFailed)
        assertTrue(reduce(loaded, SpotMapResult.BaseMap.Loaded(loaded = false)).baseMapFailed)
    }
}
