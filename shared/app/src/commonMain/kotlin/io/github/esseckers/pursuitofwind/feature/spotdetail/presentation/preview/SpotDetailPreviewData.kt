package io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.preview

import io.github.esseckers.pursuitofwind.core.refresh.RefreshStatus
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.Cached
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.data.model.MySpot
import io.github.esseckers.pursuitofwind.data.model.Profile
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.data.model.WindUnit
import io.github.esseckers.pursuitofwind.engine.model.Bearing
import io.github.esseckers.pursuitofwind.engine.model.ForecastHour
import io.github.esseckers.pursuitofwind.engine.model.ModelId
import io.github.esseckers.pursuitofwind.engine.model.ModelWind
import io.github.esseckers.pursuitofwind.engine.model.RiderProfile
import io.github.esseckers.pursuitofwind.engine.model.Sector
import io.github.esseckers.pursuitofwind.engine.model.SkillLevel
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.engine.model.ThunderRisk
import io.github.esseckers.pursuitofwind.engine.model.WindSpeed
import io.github.esseckers.pursuitofwind.feature.spotdetail.domain.entity.SpotDetailSnapshotEntity
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.Selection
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailInputs
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailState
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.viewmodel.SpotDetailReducer
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.viewmodel.SpotDetailResult
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/**
 * States of the spot detail screen for previews and UI tests: the sample rider (Alex, 80 kg, kites 7 / 9 / 12 m²) at
 * Nordstrand Bay from Saturday 08:00. Saturday builds to 18–22 kn from the southwest between 13:00 and 17:00, Sunday is
 * windy but gusty, Monday turns offshore. The models disagree a little everywhere, so the band shows. The states are
 * computed by the real mapper and engine, so they are what the app would show for this forecast. [ready] is today
 * (Saturday, from 08:00); [tomorrow] is Sunday; [catalogSpot] is a spot of the catalog that the rider does not follow,
 * with "Add to mine".
 */
internal object SpotDetailPreviewData {
    val zone: TimeZone = TimeZone.of("Europe/Berlin")
    val saturday8am: Instant = LocalDateTime(2026, 10, 24, 8, 0).toInstant(zone)
    val spotId = SpotId("nordstrand-bay")

    private val profile = Profile("Alex", RiderProfile(80.0, SkillLevel.INTERMEDIATE, listOf(7.0, 9.0, 12.0)), WindUnit.KNOTS)

    val hours: List<ForecastHour> = (0 until 96).map { forecastHour(saturday8am + it.hours) }

    val ready: SpotDetailState = state()
    val offline: SpotDetailState = state(refresh = RefreshStatus(finished = true, error = AppError.Network, startedAt = saturday8am))
    val loading: SpotDetailState = state(hours = emptyList(), refresh = RefreshStatus(refreshing = true, startedAt = saturday8am))
    val error: SpotDetailState = state(hours = emptyList(), refresh = RefreshStatus(finished = true, error = AppError.Network))
    val notFound: SpotDetailState =
        state(spot = null, catalogSpot = null, refresh = RefreshStatus(finished = true, startedAt = saturday8am))

    /** 16:11 on Saturday: the forecast starts at the current hour, so eight hours of the day are left. */
    val lateToday: SpotDetailState = leftAt(hoursGone = 8)

    /** 22:11 on Saturday: two hours of the day are left. */
    val almostMidnight: SpotDetailState = leftAt(hoursGone = 14)

    val tomorrow: SpotDetailState = state { it.copy(date = LocalDate(2026, 10, 25)) }
    val mapOffline: SpotDetailState = state { it.copy(baseMapFailed = true) }
    val catalogSpot: SpotDetailState = state(spot = null, catalogSpot = spot().spot)
    val adding: SpotDetailState = state(spot = null, catalogSpot = spot().spot) { it.copy(adding = true) }
    val addFailed: SpotDetailState = state(spot = null, catalogSpot = spot().spot) { it.copy(addError = AppError.Network) }

    private fun leftAt(hoursGone: Int): SpotDetailState =
        state(hours = hours.drop(hoursGone)) { it.copy(now = saturday8am + hoursGone.hours + 11.minutes) }

    fun spot(): MySpot =
        MySpot(
            spot =
                Spot(
                    spotId,
                    "Nordstrand Bay",
                    GeoPoint(54.5, 8.8),
                    zone,
                    listOf(Sector.of(180.0, 300.0)),
                    emptyList(),
                    Bearing(240.0),
                    "usr_andrei",
                    Instant.parse("2026-04-11T09:20:00Z"),
                ),
            drive = 2.hours,
            favorite = true,
        )

    fun state(
        spot: MySpot? = spot(),
        catalogSpot: Spot? = spot?.spot,
        hours: List<ForecastHour> = this.hours,
        refresh: RefreshStatus = RefreshStatus(finished = true, startedAt = saturday8am - 5.minutes),
        adjust: (SpotDetailInputs) -> SpotDetailInputs = { it },
    ): SpotDetailState {
        val fetched = saturday8am - 5.minutes
        val snapshot =
            SpotDetailSnapshotEntity(Cached(profile, fetched), Cached(spot, fetched), Cached(hours, fetched), Cached(catalogSpot, fetched))
        // Through the real reducer, as the screen gets it: the selection result maps these inputs.
        val inputs =
            adjust(SpotDetailInputs(spotId = spotId, snapshot = snapshot, now = saturday8am + 20.minutes, refresh = refresh))
        return SpotDetailReducer().reduce(SpotDetailState(inputs = inputs), SpotDetailResult.Selected(inputs.selection))
    }

    private fun forecastHour(start: Instant): ForecastHour {
        val local = start.toLocalDateTime(zone)
        val day = (start - saturday8am).inWholeDays.toInt()
        val (meanKn, gustKn, bearing) =
            when (day) {
                0 -> Triple(saturdayWind(local.hour), saturdayWind(local.hour) + 5.0, 235.0 + local.hour)
                1 -> Triple(17.0, 31.0, 260.0)
                else -> Triple(if (local.hour in 6..18) 16.0 else 9.0, 21.0, 95.0)
            }
        val model = { offset: Double -> ModelWind(WindSpeed.knots(meanKn + offset), WindSpeed.knots(gustKn + offset), Bearing(bearing)) }
        return ForecastHour(
            start = start,
            byModel = mapOf(ModelId.ECMWF to model(0.0), ModelId.ICON to model(-1.5), ModelId.GFS to model(2.0)),
            precipMm = 0.0,
            tempC = 14.0,
            thunderRisk = ThunderRisk.LOW,
            isDaylight = local.hour in 8..16,
        )
    }

    private fun saturdayWind(hour: Int): Double =
        when (hour) {
            in 13..16 -> 20.0 + (hour - 13)
            12, 17 -> 15.0
            else -> 9.0
        }
}
