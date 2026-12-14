package io.github.esseckers.pursuitofwind.feature.spots.presentation.preview

import io.github.esseckers.pursuitofwind.core.location.MyLocationResult
import io.github.esseckers.pursuitofwind.core.map.CatalogView
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.Cached
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.data.model.MySpot
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.engine.model.Bearing
import io.github.esseckers.pursuitofwind.engine.model.Sector
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.RemovedSpot
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotEdit
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState
import io.github.esseckers.pursuitofwind.feature.spots.presentation.viewmodel.SpotsReducer
import io.github.esseckers.pursuitofwind.feature.spots.presentation.viewmodel.SpotsResult
import kotlinx.datetime.TimeZone
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * States of the Spots tab for previews and UI tests: Nordstrand Bay (a favorite, 2 h away), Lake Weiss (added by the
 * rider, [RIDER], 45 min) and Salt Lagoon (followed but not a favorite, 2 h 40 min); the catalog has Dune Point too.
 * Built by the real reducer. The tab opens on the map; `ready` and the states that follow it are the list.
 */
internal object SpotsPreviewData {
    const val RIDER = "usr_rider"

    val nordstrand = MySpot(spot("nordstrand-bay", "Nordstrand Bay", GeoPoint(54.4936, 8.8131)), 2.hours, favorite = true)
    val lakeWeiss = MySpot(spot("lake-weiss", "Lake Weiss", GeoPoint(52.4123, 11.6274), createdBy = RIDER), 45.minutes, favorite = true)
    val saltLagoon = MySpot(spot("salt-lagoon", "Salt Lagoon", GeoPoint(53.0712, 8.2156)), 160.minutes, favorite = false)

    /** In the catalog, not followed. */
    val dunePoint = spot("dune-point", "Dune Point", GeoPoint(55.0157, 8.4352))

    private val fetchedAt = Instant.parse("2026-10-24T06:00:00Z")
    private val following = listOf(lakeWeiss, nordstrand, saltLagoon)
    private val catalog = following.map { it.spot } + dunePoint

    /** The tab opens on the map; the states of the list ask for it. */
    private val asList = SpotsResult.MapChange.ViewChosen(CatalogView.LIST)

    val loading = SpotsState()

    /** The tab's first view: every spot of the catalog on the map, the three followed ones standing out. */
    val onMap = reduce(data(following), SpotsResult.RefreshFinished(null))

    /** The map with a catalog that could not be refreshed: the list is current, the map may not be. */
    val mapStale = reduce(data(following), SpotsResult.RefreshFinished(error = null, catalogError = AppError.Network))

    /** The base map did not load before the rider chose a view: the list shows by itself. */
    val mapOffline =
        reduce(data(following), SpotsResult.RefreshFinished(AppError.Network), SpotsResult.MapChange.BaseMapLoaded(loaded = false))

    /** The rider chose the map after it failed: the map stays, with its notice. */
    val mapChosenOffline =
        reduce(
            data(following),
            SpotsResult.RefreshFinished(AppError.Network),
            SpotsResult.MapChange.BaseMapLoaded(loaded = false),
            SpotsResult.MapChange.ViewChosen(CatalogView.MAP),
            SpotsResult.MapChange.BaseMapLoaded(loaded = false),
        )

    /** The map with "My location" tapped and the position allowed: the dot shows and the camera goes to it. */
    val locating =
        reduce(data(following), SpotsResult.RefreshFinished(null), SpotsResult.Location(MyLocationResult.Answered(granted = true)))

    /** The map with "My location" tapped and the position off for the app. */
    val locationOff =
        reduce(data(following), SpotsResult.RefreshFinished(null), SpotsResult.Location(MyLocationResult.Answered(granted = false)))

    /** The map with "My location" tapped, the position allowed and the phone without one. */
    val noPosition =
        reduce(
            data(following),
            SpotsResult.RefreshFinished(null),
            SpotsResult.Location(MyLocationResult.Answered(granted = true)),
            SpotsResult.Location(MyLocationResult.Centered(found = false)),
        )

    val ready = reduce(data(following), SpotsResult.RefreshFinished(null), asList)

    /** Salt Lagoon just made a favorite, not saved yet. */
    val saving = reduce(SpotsResult.Edited(saltLagoon.spot.id, SpotEdit(driveMinutes = 160, favorite = true)), from = ready)

    /** Nordstrand Bay removed, and back in its place after "Undo" while it is followed again. */
    val restoring =
        reduce(
            data(listOf(lakeWeiss, saltLagoon)),
            SpotsResult.RefreshFinished(null),
            SpotsResult.RestoreStarted(RemovedSpot(nordstrand.spot.id, "Nordstrand Bay", 2.hours, favorite = true)),
            asList,
        )

    /** The saved spots shown while offline. */
    val offline = reduce(data(following), SpotsResult.RefreshFinished(AppError.Network), asList)

    /** The rider follows no spot and chose the list: the message offers to add some. */
    val empty = reduce(data(emptyList()), SpotsResult.RefreshFinished(null), asList)

    /** The rider follows no spot: the tab's first view is still the catalog on the map, with "Add spots" floating. */
    val emptyOnMap = reduce(data(emptyList()), SpotsResult.RefreshFinished(null))

    /** Nothing cached and no connection. */
    val error = reduce(data(emptyList(), fetched = false), SpotsResult.RefreshFinished(AppError.Network))

    private fun data(
        spots: List<MySpot>,
        fetched: Boolean = true,
    ) = SpotsResult.DataChanged(Cached(spots, if (fetched) fetchedAt else null), RIDER, if (fetched) catalog else emptyList())

    private fun reduce(
        vararg results: SpotsResult,
        from: SpotsState = SpotsState(),
    ): SpotsState = results.fold(from, SpotsReducer::reduce)

    private fun spot(
        id: String,
        name: String,
        location: GeoPoint,
        createdBy: String = "usr_andrei",
    ): Spot =
        Spot(
            id = SpotId(id),
            name = name,
            location = location,
            timeZone = TimeZone.of("Europe/Berlin"),
            rideableSectors = listOf(Sector.of(180.0, 300.0)),
            dangerSectors = emptyList(),
            water = Bearing(240.0),
            createdBy = createdBy,
            createdAt = Instant.parse("2026-04-11T09:20:00Z"),
        )
}
