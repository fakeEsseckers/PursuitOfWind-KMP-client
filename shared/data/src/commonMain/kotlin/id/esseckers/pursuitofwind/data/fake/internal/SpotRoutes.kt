package id.esseckers.pursuitofwind.data.fake.internal

import id.esseckers.pursuitofwind.contract.ApiLimits
import id.esseckers.pursuitofwind.contract.CreateSpotRequestDto
import id.esseckers.pursuitofwind.contract.GeoPointDto
import id.esseckers.pursuitofwind.contract.SectorDto
import id.esseckers.pursuitofwind.contract.SpotDto
import id.esseckers.pursuitofwind.contract.SpotForecastDto
import id.esseckers.pursuitofwind.contract.SpotListDto
import id.esseckers.pursuitofwind.contract.SpotUpdateDto
import id.esseckers.pursuitofwind.contract.WindReportDto
import id.esseckers.pursuitofwind.data.fake.ForecastProfile
import id.esseckers.pursuitofwind.data.fake.Seed
import id.esseckers.pursuitofwind.data.internal.startOfHour
import id.esseckers.pursuitofwind.engine.DecisionEngine
import id.esseckers.pursuitofwind.engine.model.Bearing
import id.esseckers.pursuitofwind.engine.model.Sector
import io.ktor.http.HttpStatusCode
import kotlin.time.Duration.Companion.hours

/** Each rider's own spots and their forecasts; a spot of another rider is `404`, like one that does not exist. */
internal class SpotRoutes(
    private val state: FakeState,
    private val seed: Seed,
) {
    fun list(call: FakeCall): FakeResponse {
        val items =
            state.spots.values
                .filter { it.userId == call.userId }
                .map { it.spot }
        return json(SpotListDto.serializer(), SpotListDto(items))
    }

    /** The fake has no map of time zones, so it always takes the phone's. */
    fun create(call: FakeCall): FakeResponse {
        val request = call.decode(CreateSpotRequestDto.serializer())
        Validation.spot(request.name, request.location, request.waterBearingDeg, request.driveMinutes, request.timeZone)
        val spot =
            SpotDto(
                id = state.nextId(SPOT_PREFIX),
                name = request.name,
                location = request.location,
                timeZone = request.timeZone,
                rideableSectors = emptyList(),
                dangerSectors = emptyList(),
                waterBearingDeg = request.waterBearingDeg,
                driveMinutes = request.driveMinutes,
            ).facing(request.waterBearingDeg)
        state.spots[spot.id] = RiderSpot(call.userId, spot, weatherAt(spot.location))
        return json(SpotDto.serializer(), spot, HttpStatusCode.Created)
    }

    /** A moved spot gets the weather of its new place and keeps its time zone. */
    fun update(call: FakeCall): FakeResponse {
        val current = ownSpot(call)
        val update = call.decode(SpotUpdateDto.serializer())
        Validation.spot(update.name, update.location, update.waterBearingDeg, update.driveMinutes)
        val spot =
            current.spot
                .copy(name = update.name, location = update.location, driveMinutes = update.driveMinutes)
                .facing(update.waterBearingDeg)
        val weather = if (spot.location == current.spot.location) current.weather else weatherAt(spot.location)
        state.spots[spot.id] = current.copy(spot = spot, weather = weather)
        return json(SpotDto.serializer(), spot)
    }

    fun delete(call: FakeCall): FakeResponse {
        state.spots.remove(ownSpot(call).spot.id)
        return noContent()
    }

    fun forecast(call: FakeCall): FakeResponse {
        val spot = ownSpot(call)
        val from = call.instantQuery("from", call.now).startOfHour()
        val hours = call.intQuery("hours", HOURS, DEFAULT_HOURS)
        val horizon = call.now.startOfHour() + HORIZON
        val count = hours.coerceAtMost(((horizon - from).inWholeHours).toInt().coerceAtLeast(0))
        // Every request is a new model run, as on a live server, so a refresh always brings a slightly different forecast.
        val run = ModelRun(number = (state.forecastRuns[spot.spot.id]?.number ?: 0) + 1, at = call.now)
        state.forecastRuns[spot.spot.id] = run
        val forecast = SpotForecastDto(spot.spot.id, call.now, ForecastGenerator.hours(spot, from, count, seed.randomSeed, run))
        return json(SpotForecastDto.serializer(), forecast)
    }

    /** Kept with the spot, and gone with it. */
    fun reportWind(call: FakeCall): FakeResponse {
        val spot = ownSpot(call)
        val report = call.decode(WindReportDto.serializer())
        Validation.windReport(report)
        state.spots[spot.spot.id] = spot.with(report)
        return noContent()
    }

    private fun ownSpot(call: FakeCall): RiderSpot {
        val id = call.pathParameter("spotId")
        return state.spots[id]?.takeIf { it.userId == call.userId } ?: throw notFound("Spot $id")
    }

    private fun weatherAt(location: GeoPointDto): ForecastProfile = seed.weather ?: PlaceForecasts.profile(location, seed.randomSeed)

    /** This spot with its water towards [waterBearingDeg] and the sectors the decision engine works out from it. */
    private fun SpotDto.facing(waterBearingDeg: Double): SpotDto {
        val sectors = DecisionEngine.sectorsFacing(Bearing(waterBearingDeg))
        return copy(
            waterBearingDeg = waterBearingDeg,
            rideableSectors = listOf(sectors.rideable.toDto()),
            dangerSectors = listOf(sectors.danger.toDto()),
        )
    }

    private fun Sector.toDto(): SectorDto = SectorDto(from.degrees, to.degrees)

    private companion object {
        const val SPOT_PREFIX = "spt"
        const val DEFAULT_HOURS = 72
        val HOURS = 1..ApiLimits.Forecast.HOURS_MAX

        /** Like real models, the fake forecasts ten days ahead. */
        val HORIZON = 240.hours
    }
}
