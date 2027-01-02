package id.esseckers.pursuitofwind.feature.spots.presentation.preview

import id.esseckers.pursuitofwind.core.map.MapWindUi
import id.esseckers.pursuitofwind.data.model.AppError
import id.esseckers.pursuitofwind.data.model.Cached
import id.esseckers.pursuitofwind.data.model.ForecastChoice
import id.esseckers.pursuitofwind.data.model.GeoPoint
import id.esseckers.pursuitofwind.data.model.Spot
import id.esseckers.pursuitofwind.data.model.WindUnit
import id.esseckers.pursuitofwind.engine.model.Bearing
import id.esseckers.pursuitofwind.engine.model.Sector
import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.engine.model.WindSpeed
import id.esseckers.pursuitofwind.feature.spots.domain.entity.RemovedSpot
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsTab
import id.esseckers.pursuitofwind.feature.spots.presentation.viewmodel.SpotsReducer
import id.esseckers.pursuitofwind.feature.spots.presentation.viewmodel.SpotsResult
import kotlinx.datetime.TimeZone
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * States of the Spots tab for previews and UI tests: Nordstrand Bay (2 h away), Lake Weiss (45 min) and Salt Lagoon
 * (2 h 40 min). Now the wind is light at the lake and good at the bay; the lagoon has no forecast of this hour. Built by
 * the real reducer.
 */
internal object SpotsPreviewData {
    val nordstrand = spot("nordstrand-bay", "Nordstrand Bay", GeoPoint(54.4936, 8.8131), 2.hours)
    val lakeWeiss = spot("lake-weiss", "Lake Weiss", GeoPoint(52.4123, 11.6274), 45.minutes)
    val saltLagoon = spot("salt-lagoon", "Salt Lagoon", GeoPoint(53.0712, 8.2156), 160.minutes)

    private val fetchedAt = Instant.parse("2026-10-24T06:00:00Z")
    private val spots = listOf(lakeWeiss, nordstrand, saltLagoon)

    private val winds =
        SpotsResult.WindChanged(
            mapOf(
                lakeWeiss.id to MapWindUi(from = Bearing(90.0), speed = WindSpeed.knots(6.0), unit = WindUnit.KNOTS),
                nordstrand.id to MapWindUi(from = Bearing(240.0), speed = WindSpeed.knots(21.0), unit = WindUnit.KNOTS),
            ),
        )

    val loading = SpotsState()
    val ready = reduce(data(spots), winds, SpotsResult.RefreshFinished(null))

    /** All spots, with Lake Weiss left out of the forecast. */
    val all = reduce(data(spots, leftOut = setOf(lakeWeiss.id)), SpotsResult.RefreshFinished(null), SpotsResult.TabShown(SpotsTab.ALL))

    /** Every spot left out: the forecast has nothing to answer. */
    val noneInForecast = reduce(data(spots, leftOut = spots.map { it.id }.toSet()), SpotsResult.RefreshFinished(null))

    /** The same without a connection. */
    val noneInForecastOffline = reduce(SpotsResult.RefreshFinished(AppError.Network), from = noneInForecast)

    /** A longer drive to Salt Lagoon on its way to the server. */
    val saving = reduce(SpotsResult.Edited(saltLagoon.id, driveMinutes = 175), from = ready)

    /** The rider asked to delete Salt Lagoon. */
    val removal = reduce(SpotsResult.RemovalAsked(saltLagoon.id), from = ready)

    /** Nordstrand Bay removed, and back in its place after "Undo" while it is added again. */
    val restoring =
        reduce(
            data(listOf(lakeWeiss, saltLagoon)),
            SpotsResult.RefreshFinished(null),
            SpotsResult.RestoreStarted(RemovedSpot(nordstrand, inForecast = true)),
        )

    /** The saved spots shown while offline. */
    val offline = reduce(data(spots), SpotsResult.RefreshFinished(AppError.Network))

    /** The rider has no spot: the message offers to add one. */
    val empty = reduce(data(emptyList()), SpotsResult.RefreshFinished(null))

    /** Nothing cached and no connection. */
    val error = reduce(data(emptyList(), fetched = false), SpotsResult.RefreshFinished(AppError.Network))

    private fun data(
        spots: List<Spot>,
        fetched: Boolean = true,
        leftOut: Set<SpotId> = emptySet(),
    ) = SpotsResult.DataChanged(ForecastChoice(Cached(spots, if (fetched) fetchedAt else null), leftOut))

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
