package io.github.esseckers.pursuitofwind.feature.spotmap.presentation.preview

import io.github.esseckers.pursuitofwind.core.location.MyLocationResult
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.engine.DecisionEngine
import io.github.esseckers.pursuitofwind.engine.model.Bearing
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spotmap.domain.entity.SpotMapSnapshotEntity
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.mapper.SpotMapStateMapper
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.PlaceSource
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapInputs
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapState
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.viewmodel.SpotMapReducer
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.viewmodel.SpotMapResult
import kotlinx.datetime.TimeZone
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours

/**
 * States of the map of spots for previews and tests: the rider's three spots on one coast. Built by the real reducer.
 */
internal object SpotMapPreviewData {
    val nordstrand = spot("nordstrand-bay", "Nordstrand Bay", GeoPoint(54.50, 8.80), water = 270.0, drive = 2.hours)
    val saltLagoon = spot("salt-lagoon", "Salt Lagoon", GeoPoint(54.45, 8.95), water = 0.0, drive = 2.hours)
    val dune = spot("dune-point", "Dune Point", GeoPoint(54.60, 8.70), water = 315.0, drive = 1.hours)

    /** Far from every spot, on the same coast. */
    val beach = GeoPoint(54.40, 8.60)

    /** About 200 m west of [beach]: the water. */
    val westOfBeach = GeoPoint(54.40, 8.597)

    /** About 300 m north of Nordstrand Bay: the same beach. */
    val nearNordstrand = GeoPoint(54.5027, 8.80)

    private val byCoordinates = SpotMapResult.Placing.SourceChosen(PlaceSource.COORDINATES)
    private val placed = SpotMapResult.Placing.Placed(beach)
    private val watered = SpotMapResult.Shoring.Tapped(westOfBeach)
    private val next = SpotMapResult.Stepping.Forward
    private val name = SpotMapResult.Describing.Renamed("Sand Spit")

    private val loaded = SpotMapResult.DataChanged(SpotMapSnapshotEntity(listOf(dune, nordstrand, saltLagoon)))

    val loading = SpotMapState()

    /** Adding a spot: the map under the pin that stands still. */
    val placing = reduce(loaded, refreshed())

    /** The saved spots while offline, and a map that could not load. */
    val offline = reduce(loaded, refreshed(AppError.Network), SpotMapResult.BaseMap.Loaded(loaded = false))

    /** Adding a spot by coordinates, nothing typed yet. */
    val typing = reduce(loaded, refreshed(), byCoordinates)

    /** The numbers the rider pasted are a place. */
    val found = reduce(loaded, refreshed(), byCoordinates, SpotMapResult.Placing.Pasted("54.4, 8.6"))

    /** A short link, which says nothing about its place. */
    val linkWithoutPlace =
        reduce(loaded, refreshed(), byCoordinates, SpotMapResult.Placing.Pasted("https://maps.example.com/AbC123"))

    /** The beach is chosen; the water not tapped yet. */
    val shoring = reduce(loaded, refreshed(), placed)

    /** The water is to the west of the beach. */
    val shored = reduce(loaded, refreshed(), placed, watered)

    /** The last step, nothing typed yet. */
    val naming = reduce(loaded, refreshed(), placed, watered, next)

    /** The pin, its water and its name: ready to save. */
    val named = reduce(loaded, refreshed(), placed, watered, next, name)

    val saving = reduce(loaded, refreshed(), placed, watered, next, name, SpotMapResult.Saving.Started)

    /** Saving the new spot failed. */
    val saveFailed =
        reduce(
            loaded,
            refreshed(),
            placed,
            watered,
            next,
            name,
            SpotMapResult.Saving.Started,
            SpotMapResult.Saving.Failed(AppError.Network),
        )

    /** The pin landed next to Nordstrand Bay. */
    val nearby = reduce(loaded, refreshed(), SpotMapResult.Placing.Placed(nearNordstrand))

    /** Dune Point opened to be changed: the stepper shows the drive to it (1 h). */
    val editing = reduceFrom(opened(editing = dune.id), loaded, refreshed())

    /** Dune Point is being moved: the map goes back to it under the pin that stands still. */
    val moving = reduceFrom(editing, SpotMapResult.Stepping.MoveStarted)

    /** Salt Lagoon shown from its own screen: the camera on it, and chosen as if its marker had been tapped. */
    val showing = reduceFrom(opened(showing = saltLagoon.id), loaded, refreshed())

    /** The rider tapped "My location" and the position is allowed: the dot shows and the camera goes to it. */
    val locating = reduce(loaded, refreshed(), SpotMapResult.Location(MyLocationResult.Answered(granted = true)))

    /** The rider tapped "My location" and the position is off for the app. */
    val locationOff = reduce(loaded, refreshed(), SpotMapResult.Location(MyLocationResult.Answered(granted = false)))

    /** The position is allowed but the phone has none. */
    val noPosition =
        reduce(
            loaded,
            refreshed(),
            SpotMapResult.Location(MyLocationResult.Answered(granted = true)),
            SpotMapResult.Location(MyLocationResult.Centered(found = false)),
        )

    private fun refreshed(error: AppError? = null) = SpotMapResult.RefreshFinished(error)

    private fun reduce(vararg results: SpotMapResult): SpotMapState = reduceFrom(SpotMapState(), *results)

    private fun opened(
        editing: SpotId? = null,
        showing: SpotId? = null,
    ): SpotMapState = SpotMapStateMapper.map(SpotMapInputs.opened(editing, showing))

    private fun reduceFrom(
        start: SpotMapState,
        vararg results: SpotMapResult,
    ): SpotMapState = results.fold(start, SpotMapReducer::reduce)

    private fun spot(
        id: String,
        name: String,
        location: GeoPoint,
        water: Double,
        drive: Duration,
    ): Spot {
        val sectors = DecisionEngine.sectorsFacing(Bearing(water))
        return Spot(
            id = SpotId(id),
            name = name,
            location = location,
            timeZone = TimeZone.of("Europe/Berlin"),
            rideableSectors = listOf(sectors.rideable),
            dangerSectors = listOf(sectors.danger),
            water = Bearing(water),
            drive = drive,
        )
    }
}
