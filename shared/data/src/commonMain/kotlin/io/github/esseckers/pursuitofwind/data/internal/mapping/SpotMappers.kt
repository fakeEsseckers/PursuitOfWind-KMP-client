package io.github.esseckers.pursuitofwind.data.internal.mapping

import co.touchlab.kermit.Logger
import io.github.esseckers.pursuitofwind.contract.ContractJson
import io.github.esseckers.pursuitofwind.contract.ForecastHourDto
import io.github.esseckers.pursuitofwind.contract.ModelWindDto
import io.github.esseckers.pursuitofwind.contract.SectorDto
import io.github.esseckers.pursuitofwind.contract.SpotDto
import io.github.esseckers.pursuitofwind.data.internal.local.ForecastHourEntity
import io.github.esseckers.pursuitofwind.data.internal.local.SpotEntity
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.engine.model.Bearing
import io.github.esseckers.pursuitofwind.engine.model.ForecastHour
import io.github.esseckers.pursuitofwind.engine.model.ModelId
import io.github.esseckers.pursuitofwind.engine.model.Sector
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import kotlinx.datetime.IllegalTimeZoneException
import kotlinx.datetime.TimeZone
import kotlinx.serialization.builtins.ListSerializer
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

// DTO → cache entity → domain. DTOs never leave the data layer.

private val SECTORS = ListSerializer(SectorDto.serializer())
private val MODELS = ListSerializer(ModelWindDto.serializer())

/**
 * The cache row for this spot. Checked by mapping it back ([toSpot]): a spot with broken sectors throws here, so it
 * never reaches the cache, where it would break every read of the spot list.
 */
internal fun SpotDto.toEntity(): SpotEntity {
    if (zoneOrNull(timeZone) == null) Logger.withTag("data").w { "Spot $id is in $timeZone, which this phone does not know" }
    return toUncheckedEntity().also { it.toSpot() }
}

/** The valid ones of [spots]; invalid spots are logged and left out. */
internal fun validEntities(spots: List<SpotDto>): List<SpotEntity> =
    spots.mapNotNull { spot ->
        runCatching { spot.toEntity() }
            .onFailure { Logger.withTag("data").w(it) { "Spot ${spot.id} is not valid and is not cached" } }
            .getOrNull()
    }

private fun SpotDto.toUncheckedEntity(): SpotEntity =
    SpotEntity(
        id = id,
        name = name,
        latitude = location.lat,
        longitude = location.lon,
        timeZone = timeZone,
        rideableSectors = ContractJson.encodeToString(SECTORS, rideableSectors),
        dangerSectors = ContractJson.encodeToString(SECTORS, dangerSectors),
        waterBearingDeg = waterBearingDeg,
        driveMinutes = driveMinutes,
    )

/**
 * The spot as the app uses it. The server names the zone of the place, and an old phone's zone data can lack one that was
 * renamed or made since: then the spot is in [phonesZone]. Its hours, and with them the verdict on them, can be wrong
 * when it lies in another zone than the phone, but a spot left out could not be used or even deleted. The cache keeps
 * the server's name, so the spot is right as soon as the phone knows it.
 */
internal fun SpotEntity.toSpot(phonesZone: TimeZone = TimeZone.currentSystemDefault()): Spot =
    Spot(
        id = SpotId(id),
        name = name,
        location = GeoPoint(latitude, longitude),
        timeZone = zoneOrNull(timeZone) ?: phonesZone,
        rideableSectors = sectors(rideableSectors),
        dangerSectors = sectors(dangerSectors),
        water = Bearing(waterBearingDeg),
        drive = driveMinutes.minutes,
    )

/** The zone called [id], or null if this phone does not know it. */
private fun zoneOrNull(id: String): TimeZone? =
    try {
        TimeZone.of(id)
    } catch (_: IllegalTimeZoneException) {
        null
    }

private fun sectors(json: String): List<Sector> = ContractJson.decodeFromString(SECTORS, json).map { it.toSector() }

internal fun ForecastHourDto.toEntity(spotId: String): ForecastHourEntity =
    ForecastHourEntity(
        spotId = spotId,
        start = start.toEpochMilliseconds(),
        models = ContractJson.encodeToString(MODELS, models),
        precipitationMm = precipitationMm,
        temperatureC = temperatureC,
        thunderRisk = thunderRisk.name,
        isDaylight = isDaylight,
    )

internal fun ForecastHourEntity.toForecastHour(): ForecastHour =
    ForecastHour(
        start = Instant.fromEpochMilliseconds(start),
        byModel = ContractJson.decodeFromString(MODELS, models).associate { ModelId(it.model) to it.toModelWind() },
        precipMm = precipitationMm,
        tempC = temperatureC,
        thunderRisk = cachedThunderRisk(thunderRisk),
        isDaylight = isDaylight,
    )
