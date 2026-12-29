package io.github.esseckers.pursuitofwind.data.model

import io.github.esseckers.pursuitofwind.engine.model.Bearing
import io.github.esseckers.pursuitofwind.engine.model.Sector
import io.github.esseckers.pursuitofwind.engine.model.SpotConfig
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import kotlinx.datetime.TimeZone
import kotlin.time.Duration

/**
 * A spot the rider added; nobody else sees it. [water] is the direction from the beach to open water, which the sectors
 * come from; [drive] is the one-way drive from home.
 */
public data class Spot(
    val id: SpotId,
    val name: String,
    val location: GeoPoint,
    val timeZone: TimeZone,
    val rideableSectors: List<Sector>,
    val dangerSectors: List<Sector>,
    val water: Bearing,
    val drive: Duration,
) {
    /** The spot as the decision engine sees it. */
    public fun toSpotConfig(): SpotConfig =
        SpotConfig(
            id = id,
            name = name,
            timeZone = timeZone,
            rideableSectors = rideableSectors,
            dangerSectors = dangerSectors,
            drive = drive,
        )
}

public data class GeoPoint(
    val latitude: Double,
    val longitude: Double,
)
