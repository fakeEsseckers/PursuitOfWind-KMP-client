package io.github.esseckers.pursuitofwind.feature.spots.presentation.preview

import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.Cached
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.engine.model.Bearing
import io.github.esseckers.pursuitofwind.engine.model.Sector
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState
import io.github.esseckers.pursuitofwind.feature.spots.presentation.viewmodel.SpotsReducer
import io.github.esseckers.pursuitofwind.feature.spots.presentation.viewmodel.SpotsResult
import kotlinx.datetime.TimeZone
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * States of the Spots tab for previews and UI tests: Nordstrand Bay (2 h away), Lake Weiss (45 min) and Salt Lagoon
 * (2 h 40 min). Built by the real reducer.
 */
internal object SpotsPreviewData {
    val nordstrand = spot("nordstrand-bay", "Nordstrand Bay", GeoPoint(54.4936, 8.8131), 2.hours)
    val lakeWeiss = spot("lake-weiss", "Lake Weiss", GeoPoint(52.4123, 11.6274), 45.minutes)
    val saltLagoon = spot("salt-lagoon", "Salt Lagoon", GeoPoint(53.0712, 8.2156), 160.minutes)

    private val fetchedAt = Instant.parse("2026-10-24T06:00:00Z")
    private val spots = listOf(lakeWeiss, nordstrand, saltLagoon)

    val loading = SpotsState()
    val ready = reduce(data(spots), SpotsResult.RefreshFinished(null))

    /** The drive to Salt Lagoon just made a step longer, not saved yet. */
    val saving = reduce(SpotsResult.Edited(saltLagoon.id, driveMinutes = 175), from = ready)

    /** Nordstrand Bay removed, and back in its place after "Undo" while it is added again. */
    val restoring =
        reduce(data(listOf(lakeWeiss, saltLagoon)), SpotsResult.RefreshFinished(null), SpotsResult.RestoreStarted(nordstrand))

    /** The saved spots shown while offline. */
    val offline = reduce(data(spots), SpotsResult.RefreshFinished(AppError.Network))

    /** The rider has no spot: the message offers to add one. */
    val empty = reduce(data(emptyList()), SpotsResult.RefreshFinished(null))

    /** Nothing cached and no connection. */
    val error = reduce(data(emptyList(), fetched = false), SpotsResult.RefreshFinished(AppError.Network))

    private fun data(
        spots: List<Spot>,
        fetched: Boolean = true,
    ) = SpotsResult.DataChanged(Cached(spots, if (fetched) fetchedAt else null))

    private fun reduce(
        vararg results: SpotsResult,
        from: SpotsState = SpotsState(),
    ): SpotsState = results.fold(from, SpotsReducer::reduce)

    private fun spot(
        id: String,
        name: String,
        location: GeoPoint,
        drive: Duration,
    ): Spot =
        Spot(
            id = SpotId(id),
            name = name,
            location = location,
            timeZone = TimeZone.of("Europe/Berlin"),
            rideableSectors = listOf(Sector.of(180.0, 300.0)),
            dangerSectors = emptyList(),
            water = Bearing(240.0),
            drive = drive,
        )
}
