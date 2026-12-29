package io.github.esseckers.pursuitofwind.core.link

import io.github.esseckers.pursuitofwind.data.model.GeoPoint

/**
 * The place [link] carries in the shapes the common maps write (Google, Apple, Yandex, 2GIS, OpenStreetMap, Waze, Bing,
 * `geo:`), read from its text alone; null for a link that does not say. What names a place wins over what only says
 * where the map looks.
 */
internal fun placeInLink(link: String): GeoPoint? {
    val decoded = decode(link)
    val longitudeFirst = LONGITUDE_FIRST_HOSTS.containsMatchIn(decoded)
    val parameters = parametersOf(decoded)
    return GOOGLE_PLACE.places(decoded) { place(it.groupValues[1].toDouble(), it.groupValues[2].toDouble()) }
        ?: SPLIT_PARAMETERS.firstNotNullOfOrNull { (latitude, longitude) -> splitPlace(parameters[latitude], parameters[longitude]) }
        ?: PAIR_PARAMETERS.firstNotNullOfOrNull { name ->
            parameters[name]?.let { pairPlace(PAIR_VALUE, it, longitudeFirst && name in LONGITUDE_FIRST_PARAMETERS) }
        }
        ?: pairPlace(GEO, decoded, longitudeFirst = false)
        ?: pairPlace(EXACT_PAIR, decoded, longitudeFirst)
        // Google writes the place it found by coordinates into the path: /maps/place/54°36'37"N 8°21'25"E/.
        ?: placeInText(decoded)
}

/** The parameters of a link by name, after `?` or `#`; `&amp;`, as copied from a web page, separates them too. */
private fun parametersOf(link: String): Map<String, String> =
    link
        .split('?', '&', '#', ';')
        .mapNotNull { part -> part.split('=', limit = 2).takeIf { it.size == 2 } }
        // A route is its points from start to end: the place is the last one.
        .associate { (name, value) -> name.lowercase() to if (name == ROUTE_PARAMETER) value.substringAfterLast('~') else value }

private fun splitPlace(
    latitude: String?,
    longitude: String?,
): GeoPoint? {
    val north = latitude?.toDoubleOrNull()
    val east = longitude?.toDoubleOrNull()
    return if (north != null && east != null) place(north, east) else null
}

private fun pairPlace(
    pattern: Regex,
    text: String,
    longitudeFirst: Boolean,
): GeoPoint? =
    pattern.places(text) {
        val first = it.groupValues[1].toDouble()
        val second = it.groupValues[2].toDouble()
        when {
            // `geo:0,0?q=…`, the way to say "no coordinates, search for this".
            first == 0.0 && second == 0.0 -> null

            longitudeFirst -> place(latitude = second, longitude = first)

            else -> latitudeFirst(first, second)
        }
    }

/** Percent-encoded bytes as text, and `+` as a space. A percent sign that encodes nothing stays. */
private fun decode(link: String): String {
    val bytes = ArrayList<Byte>(link.length)
    var index = 0
    while (index < link.length) {
        val char = link[index]
        val code = if (char == '%') link.drop(index + 1).take(ENCODED_DIGITS).toByteCodeOrNull() else null
        if (code != null) {
            bytes += code
            index += 1 + ENCODED_DIGITS
        } else {
            bytes += (if (char == '+') " " else char.toString()).encodeToByteArray().asList()
            index++
        }
    }
    return plain(bytes.toByteArray().decodeToString())
}

private fun String.toByteCodeOrNull(): Byte? = takeIf { it.length == ENCODED_DIGITS }?.toIntOrNull(HEX)?.toByte()

private const val ENCODED_DIGITS = 2
private const val HEX = 16

/** Yandex Maps' route: `rtext=55.75,37.61~54.6102,8.3569`, latitude first. */
private const val ROUTE_PARAMETER = "rtext"

/** The place of a Google Maps page (`!3d54.6102!4d8.3569`); the `@` of the same link is only where the camera looks. */
private val GOOGLE_PLACE = Regex("""!3d(-?\d{1,3}\.\d+)!4d(-?\d{1,3}\.\d+)""")

private val SPLIT_PARAMETERS = listOf("mlat" to "mlon", "lat" to "lon", "lat" to "lng", "latitude" to "longitude")

/** From the ones that name a place to the ones that only say where the map looks. */
private val PAIR_PARAMETERS =
    listOf("whatshere[point]", "poi[point]", "pt", "coordinate", "query", "q", "destination", "daddr", "to") +
        listOf(ROUTE_PARAMETER, "text", "center", "cp", "ll", "m")

/** A parameter that is a place: `54.6102,8.3569`, with a zoom or a label after it at most. */
private val PAIR_VALUE = Regex("""^\s*(?:loc:|ll\.)?\s*(-?\d{1,3}(?:\.\d+)?)\s*[,~ ]\s*(-?\d{1,3}(?:\.\d+)?)\s*(?:[,/~(].*)?$""")
private val GEO = Regex("""^geo:(-?\d{1,3}(?:\.\d+)?),(-?\d{1,3}(?:\.\d+)?)""", RegexOption.IGNORE_CASE)

/** Two exact numbers anywhere else: `/@54.6102,8.3569,13z`, `#map=13/54.6102/8.3569`. */
private val EXACT_PAIR = Regex("""(?:^|[^\d.])(-?\d{1,3}\.\d{3,})[,/~_ ]\s*(-?\d{1,3}\.\d{3,})""")

/** Yandex Maps and 2GIS write longitude first in their paths and in these parameters. */
private val LONGITUDE_FIRST_HOSTS =
    Regex("""^(?:https?://)?(?:[a-z0-9-]+\.)*(?:yandex|2gis)\.[a-z.]+(?:[/:?]|$)""", RegexOption.IGNORE_CASE)
private val LONGITUDE_FIRST_PARAMETERS = setOf("whatshere[point]", "poi[point]", "pt", "ll", "m")
