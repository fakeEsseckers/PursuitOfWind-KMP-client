package io.github.esseckers.pursuitofwind.contract

import kotlinx.serialization.Serializable

@Serializable
public data class GeoPointDto(
    val lat: Double,
    val lon: Double,
)

/** Clockwise arc of wind directions in degrees, both ends included; wraps past north when [fromDeg] > [toDeg]. */
@Serializable
public data class SectorDto(
    val fromDeg: Double,
    val toDeg: Double,
)

/**
 * A spot the rider added; only they see it. [waterBearingDeg] is the direction from the beach to open water, which the
 * server works the sectors out from; [driveMinutes] is the one-way drive from the rider's home.
 */
@Serializable
public data class SpotDto(
    val id: String,
    val name: String,
    val location: GeoPointDto,
    val timeZone: String,
    val rideableSectors: List<SectorDto>,
    val dangerSectors: List<SectorDto>,
    val waterBearingDeg: Double,
    val driveMinutes: Int,
)

/** `GET /v1/spots`: every spot of the rider. */
@Serializable
public data class SpotListDto(
    val items: List<SpotDto>,
)

/**
 * `POST /v1/spots`. [timeZone] is the device's as a region id (`Europe/Berlin`) or `UTC`: the server works the spot's
 * zone out from the location and takes this one only when it cannot.
 */
@Serializable
public data class CreateSpotRequestDto(
    val name: String,
    val location: GeoPointDto,
    val waterBearingDeg: Double,
    val driveMinutes: Int,
    val timeZone: String,
)

/** `PUT /v1/spots/{spotId}`. */
@Serializable
public data class SpotUpdateDto(
    val name: String,
    val location: GeoPointDto,
    val waterBearingDeg: Double,
    val driveMinutes: Int,
)
