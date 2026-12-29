package io.github.esseckers.pursuitofwind.core.link

import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * [point] as riders copy it from any map: `54.6102, 8.3569`. Five decimals at most, about a metre, and written the same
 * in every language, so [readPlace] and every maps app read it back.
 */
internal fun coordinatesText(point: GeoPoint): String =
    "${decimal(point.latitude, TEXT_DECIMALS)}, ${decimal(point.longitude, TEXT_DECIMALS)}"

/**
 * The link that shows [point] on Google Maps (the Maps URLs, `api=1`): it opens in the app or in a browser, on any phone.
 * It carries the place and nothing else. [readPlace] reads the place back from it.
 */
internal fun placeLink(point: GeoPoint): String = "https://www.google.com/maps/search/?api=1&query=${linkPlace(point)}"

/** `latitude,longitude` for a link: the comma is written as `%2C`, as in the documented form. */
internal fun linkPlace(point: GeoPoint): String = "${decimal(point.latitude, LINK_DECIMALS)}%2C${decimal(point.longitude, LINK_DECIMALS)}"

/**
 * [value] as plain decimal text with a dot and at most [decimals] decimals, without trailing zeros, never in scientific
 * notation (`Double.toString()` writes `1.0E-5`) and never by locale. Built from whole numbers so no platform is involved.
 */
private fun decimal(
    value: Double,
    decimals: Int,
): String {
    require(value.isFinite()) { "A coordinate must be finite: $value" }
    var scale = 1L
    repeat(decimals) { scale *= DECIMAL_BASE }
    val scaled = (abs(value) * scale).roundToLong()
    val whole = scaled / scale
    val fraction = (scaled % scale).toString().padStart(decimals, '0').trimEnd('0')
    // A value that rounds to zero is written without a sign: "-0" says nothing more than "0".
    val sign = if (value < 0 && scaled != 0L) "-" else ""
    return if (fraction.isEmpty()) "$sign$whole" else "$sign$whole.$fraction"
}

private const val DECIMAL_BASE = 10
private const val LINK_DECIMALS = 6
private const val TEXT_DECIMALS = 5
