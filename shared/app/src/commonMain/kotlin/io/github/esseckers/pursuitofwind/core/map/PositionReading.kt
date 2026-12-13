package io.github.esseckers.pursuitofwind.core.map

import org.maplibre.spatialk.geojson.Position

/** What the phone says about the rider's position while a request to go to it waits. */
internal sealed interface PositionReading {
    /** A position is known. */
    data class Fix(
        val position: Position,
    ) : PositionReading

    /** Location services are off on the phone: no position will come. */
    data object ServicesOff : PositionReading
}
