package io.github.esseckers.pursuitofwind.core.link

import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * The link that shows the way to [destination] in Google Maps (the Maps URLs, `api=1`). It carries the destination and
 * nothing else: no travel mode (Google Maps picks one), no start (Maps uses the device's own position, which the app never
 * reads for this) and no `dir_action` (the route is shown, not started). [destination] must be finite, as every spot's place is.
 */
internal fun routeLink(destination: GeoPoint): String {
    val place = "${decimal(destination.latitude)},${decimal(destination.longitude)}"
    // The comma of "latitude,longitude" is written as %2C, as in the documented form.
    return "https://www.google.com/maps/dir/?api=1&destination=${place.replace(",", "%2C")}"
}

/**
 * [value] as plain decimal text with a dot and at most six decimals, without trailing zeros, never in scientific
 * notation (`Double.toString()` writes `1.0E-5`) and never by locale. Built from whole numbers so no platform is involved.
 */
private fun decimal(value: Double): String {
    require(value.isFinite()) { "A coordinate must be finite: $value" }
    val scaled = (abs(value) * DECIMAL_SCALE).roundToLong()
    val whole = scaled / DECIMAL_SCALE
    val fraction = (scaled % DECIMAL_SCALE).toString().padStart(DECIMALS, '0').trimEnd('0')
    // A value that rounds to zero is written without a sign: "-0" says nothing more than "0".
    val sign = if (value < 0 && scaled != 0L) "-" else ""
    return if (fraction.isEmpty()) "$sign$whole" else "$sign$whole.$fraction"
}

private const val DECIMALS = 6
private const val DECIMAL_SCALE = 1_000_000L
