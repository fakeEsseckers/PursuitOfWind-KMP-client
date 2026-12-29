package io.github.esseckers.pursuitofwind.feature.spotmap.presentation.preview

import io.github.esseckers.pursuitofwind.core.location.MyLocationResult
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.engine.DecisionEngine
import io.github.esseckers.pursuitofwind.engine.model.Bearing
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spotmap.domain.entity.SpotMapSnapshotEntity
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

    private val loaded = SpotMapResult.DataChanged(SpotMapSnapshotEntity(listOf(dune, nordstrand, saltLagoon)))

    val loading = SpotMapState()

    /** The spots, nothing placed or tapped yet. */
    val browsing = reduce(loaded, refreshed())

    /** The saved spots while offline, and a map that could not load. */
    val offline = reduce(loaded, refreshed(AppError.Network), SpotMapResult.BaseMap.Loaded(loaded = false))

    /** A pin on a beach without a spot; the water not tapped yet. */
    val pinned = reduce(loaded, refreshed(), SpotMapResult.Placing.LongPressed(beach))

    /** The pin, its water and its name: ready to save. */
    val placed =
        reduce(
            loaded,
            refreshed(),
            SpotMapResult.Placing.LongPressed(beach),
            SpotMapResult.Placing.Tapped(westOfBeach),
            SpotMapResult.Placing.Renamed("Sand Spit"),
        )

    /** Saving the new spot failed. */
    val saveFailed =
        reduce(
            loaded,
            refreshed(),
            SpotMapResult.Placing.LongPressed(beach),
            SpotMapResult.Placing.Tapped(westOfBeach),
            SpotMapResult.Placing.Renamed("Sand Spit"),
            SpotMapResult.Saving.Started,
            SpotMapResult.Saving.Failed(AppError.Network),
        )

    /** The pin landed next to Nordstrand Bay. */
    val nearby = reduce(loaded, refreshed(), SpotMapResult.Placing.LongPressed(nearNordstrand))

    /** Dune Point tapped. */
    val selected = reduce(loaded, refreshed(), SpotMapResult.Choosing.Selected(dune.id))

    /** Dune Point opened to be changed: the stepper shows the drive to it (1 h). */
    val editing = reduceFrom(SpotMapState(inputs = SpotMapInputs(editing = dune.id, editOnly = true)), loaded, refreshed())

    /** Salt Lagoon shown from its own screen: the camera on it, and chosen as if its marker had been tapped. */
    val showing =
        reduceFrom(
            SpotMapState(inputs = SpotMapInputs(showing = saltLagoon.id, selected = saltLagoon.id)),
            loaded,
            refreshed(),
        )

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
