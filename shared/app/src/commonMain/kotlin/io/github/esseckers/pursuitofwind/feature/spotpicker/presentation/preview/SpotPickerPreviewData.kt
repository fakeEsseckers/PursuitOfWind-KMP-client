package io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.preview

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
import io.github.esseckers.pursuitofwind.feature.spotpicker.domain.entity.SpotPickerSnapshotEntity
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.model.SpotPickerState
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.viewmodel.SpotPickerReducer
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.viewmodel.SpotPickerResult
import kotlinx.datetime.TimeZone
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/**
 * States of the spot picker for previews and UI tests: a catalog of four spots, added from Nordstrand Bay (the first)
 * to Dune Point (the latest), with Nordstrand Bay followed as a favorite at 2 h. Built by the real reducer. The picker
 * opens on the map, so the states of the list ask for it; `onMap`, `mapClear` and `mapOffline` are the map.
 */
internal object SpotPickerPreviewData {
    val nordstrand = spot("nordstrand-bay", "Nordstrand Bay", GeoPoint(54.4936, 8.8131), added = "2026-04-11T09:20:00Z")
    val saltLagoon = spot("salt-lagoon", "Salt Lagoon", GeoPoint(53.0712, 8.2156), added = "2026-05-03T16:45:00Z")
    val lakeWeiss = spot("lake-weiss", "Lake Weiss", GeoPoint(52.4123, 11.6274), added = "2026-05-24T11:10:00Z")
    val dune = spot("dune-point", "Dune Point", GeoPoint(55.0157, 8.4352), added = "2026-06-14T08:30:00Z")

    private val fetchedAt = Instant.parse("2026-10-24T06:00:00Z")
    private val catalog = listOf(dune, lakeWeiss, nordstrand, saltLagoon)
    private val following = listOf(MySpot(nordstrand, 2.hours, favorite = true))

    /** The picker opens on the map; these states are the list. */
    private val asList = SpotPickerResult.MapChange.ViewChosen(CatalogView.LIST)

    val loading = SpotPickerState()

    /** A new rider: the catalog, nothing chosen yet. */
    val fresh = reduce(SpotPickerResult.DataChanged(SpotPickerSnapshotEntity(Cached(catalog, fetchedAt), emptyList())), refreshed(), asList)

    /** Nordstrand Bay followed, and Lake Weiss just chosen. */
    val chosen =
        reduce(
            SpotPickerResult.DataChanged(SpotPickerSnapshotEntity(Cached(catalog, fetchedAt), following)),
            refreshed(),
            asList,
            SpotPickerResult.Toggled(lakeWeiss.id),
        )

    /** The saved catalog shown while offline. */
    val offline =
        reduce(
            SpotPickerResult.DataChanged(SpotPickerSnapshotEntity(Cached(catalog, fetchedAt), following)),
            refreshed(AppError.Network),
            asList,
        )

    /** The catalog came back empty. */
    val empty = reduce(SpotPickerResult.DataChanged(SpotPickerSnapshotEntity(Cached(emptyList(), fetchedAt), emptyList())), refreshed())

    /** Nothing cached and no connection. */
    val error =
        reduce(SpotPickerResult.DataChanged(SpotPickerSnapshotEntity(Cached(emptyList(), null), emptyList())), refreshed(AppError.Network))

    /** The catalog on the map, Lake Weiss picked on it. */
    val onMap =
        reduce(
            SpotPickerResult.DataChanged(SpotPickerSnapshotEntity(Cached(catalog, fetchedAt), following)),
            refreshed(),
            SpotPickerResult.MapChange.ViewChosen(CatalogView.MAP),
            SpotPickerResult.MapChange.Picked(lakeWeiss.id),
        )

    /** The catalog on the map with nothing picked and nothing to say: no panel under the map. */
    val mapClear =
        reduce(
            SpotPickerResult.DataChanged(SpotPickerSnapshotEntity(Cached(catalog, fetchedAt), following)),
            refreshed(),
            SpotPickerResult.MapChange.ViewChosen(CatalogView.MAP),
        )

    /** The map offline before a spot is picked on it: the saved catalog, and no base map. */
    val mapOffline =
        reduce(
            SpotPickerResult.DataChanged(SpotPickerSnapshotEntity(Cached(catalog, fetchedAt), following)),
            refreshed(AppError.Network),
            SpotPickerResult.MapChange.ViewChosen(CatalogView.MAP),
            SpotPickerResult.MapChange.BaseMapLoaded(loaded = false),
        )

    /** Saving the choice failed. */
    val saveFailed =
        reduce(
            SpotPickerResult.DataChanged(SpotPickerSnapshotEntity(Cached(catalog, fetchedAt), following)),
            refreshed(),
            asList,
            SpotPickerResult.Toggled(lakeWeiss.id),
            SpotPickerResult.SaveStarted,
            SpotPickerResult.SaveFinished(AppError.Server(503)),
        )

    /** The map with "My location" tapped and the position allowed: the dot shows and the camera goes to it. */
    val locating =
        reduce(
            SpotPickerResult.DataChanged(SpotPickerSnapshotEntity(Cached(catalog, fetchedAt), following)),
            refreshed(),
            SpotPickerResult.MapChange.ViewChosen(CatalogView.MAP),
            SpotPickerResult.Location(MyLocationResult.Answered(granted = true)),
        )

    /** The map with "My location" tapped and the position off for the app. */
    val locationOff =
        reduce(
            SpotPickerResult.DataChanged(SpotPickerSnapshotEntity(Cached(catalog, fetchedAt), following)),
            refreshed(),
            SpotPickerResult.MapChange.ViewChosen(CatalogView.MAP),
            SpotPickerResult.Location(MyLocationResult.Answered(granted = false)),
        )

    /** The map with "My location" tapped, the position allowed and the phone without one. */
    val noPosition =
        reduce(
            SpotPickerResult.DataChanged(SpotPickerSnapshotEntity(Cached(catalog, fetchedAt), following)),
            refreshed(),
            SpotPickerResult.MapChange.ViewChosen(CatalogView.MAP),
            SpotPickerResult.Location(MyLocationResult.Answered(granted = true)),
            SpotPickerResult.Location(MyLocationResult.Centered(found = false)),
        )

    private fun refreshed(error: AppError? = null) = SpotPickerResult.RefreshFinished(error)

    private fun reduce(vararg results: SpotPickerResult): SpotPickerState = results.fold(SpotPickerState(), SpotPickerReducer::reduce)

    private fun spot(
        id: String,
        name: String,
        location: GeoPoint,
        added: String,
    ): Spot =
        Spot(
            id = SpotId(id),
            name = name,
            location = location,
            timeZone = TimeZone.of("Europe/Berlin"),
            rideableSectors = listOf(Sector.of(180.0, 300.0)),
            dangerSectors = emptyList(),
            water = Bearing(240.0),
            createdBy = "usr_andrei",
            createdAt = Instant.parse(added),
        )
}
