package io.github.esseckers.pursuitofwind.core.link

import io.github.esseckers.pursuitofwind.data.model.GeoPoint

/**
 * The place [link] carries in the shapes the common maps write (Google, Apple, Yandex, 2GIS, OpenStreetMap, Waze, Bing,
 * `geo:`), read from its text alone; null for a link that does not say. What names a place wins over what only says
 * where the map looks. Of a route only its end counts, and one that ends at a name has no place: its start may be
 * somebody's home.
 */
internal fun placeInLink(link: String): GeoPoint? {
    val decoded = decode(link)
    val parameters = parametersOf(decoded)
    val longitudeFirst = LONGITUDE_FIRST_HOSTS.containsMatchIn(decoded)
    val route = routeStops(decoded, parameters)
    return if (route != null) {
        route.lastOrNull()?.let { end ->
            // 2GIS writes longitude first; Yandex, the other one that does, does not in its routes.
            pairPlace(PAIR_VALUE, end, longitudeFirst = POINTS_PATH in decoded || ROUTE_SEARCH_PATH in decoded) ?: placeInText(end)
        }
    } else {
        namedPlace(decoded, parameters, longitudeFirst)
    }
}

/** The stops of a link that shows a way, from its start to its end; null for any other link. */
private fun routeStops(
    link: String,
    parameters: Map<String, String>,
): List<String>? {
    val path = link.substringBefore('?').substringBefore('#')
    val directions = path.substringAfter(DIRECTIONS_PATH, "").split('/').takeWhile { !it.startsWith("@") && !it.startsWith("data=") }
    return when {
        // The id of a place follows its point.
        POINTS_PATH in path -> path.substringAfter(POINTS_PATH).split('|').map { it.substringBefore(';').substringBefore('/') }

        ROUTE_SEARCH_PATH in path -> listOf(path.substringAfter(END_PATH, "").substringBefore('/'))

        // The first one is the start, given or left blank.
        directions.any { it.isNotBlank() } -> directions.drop(1).filter { it.isNotBlank() }

        // On a page of directions only: elsewhere "to" can be anything.
        path.endsWith(DIRECTIONS_PAGE) && END_PARAMETER in parameters -> listOf(parameters.getValue(END_PARAMETER))

        else -> ROUTE_PARAMETERS.firstNotNullOfOrNull { (name, separator) -> parameters[name]?.split(separator) } ?: startAlone(parameters)
    }
}

/** The stops of a way that says where it starts and not where it ends: none to go by. Null when nothing says a start either. */
private fun startAlone(parameters: Map<String, String>): List<String>? =
    emptyList<String>().takeIf { START_PARAMETERS.any { name -> parameters[name]?.let(PAIR_VALUE::containsMatchIn) == true } }

private fun namedPlace(
    link: String,
    parameters: Map<String, String>,
    longitudeFirst: Boolean,
): GeoPoint? {
    val pairs = if (longitudeFirst) PAIR_PARAMETERS + LONGITUDE_FIRST_HOSTS_PARAMETERS else PAIR_PARAMETERS
    return GOOGLE_PLACE.places(link) { place(it.groupValues[1].toDouble(), it.groupValues[2].toDouble()) }
        ?: SPLIT_PARAMETERS.firstNotNullOfOrNull { (latitude, longitude) -> splitPlace(parameters[latitude], parameters[longitude]) }
        ?: pairs.firstNotNullOfOrNull { name ->
            parameters[name]?.let { pairPlace(PAIR_VALUE, it, longitudeFirst && name in LONGITUDE_FIRST_PARAMETERS) }
        }
        ?: pairPlace(GEO, link, longitudeFirst = false)
        ?: pairPlace(EXACT_PAIR, link, longitudeFirst)
        // Google writes the place it found by coordinates into the path: /maps/place/54°36'37"N 8°21'25"E/.
        ?: placeInText(link)
}

/** The parameters of a link by name, after `?` or `#`; `&amp;`, as copied from a web page, separates them too. */
private fun parametersOf(link: String): Map<String, String> =
    link
        .replace("&amp;", "&")
        .split('?', '&', '#')
        .mapNotNull { part -> part.split('=', limit = 2).takeIf { it.size == 2 } }
        .associate { (name, value) -> name.lowercase() to value }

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

/** Google's `/maps/dir/54.1,8.1/54.6102,8.3569/` and 2GIS' `/directions/points/8.1,54.1|8.3569,54.6102`. */
private const val DIRECTIONS_PATH = "/dir/"
private const val POINTS_PATH = "/points/"

/** 2GIS' other one, `/routeSearch/rsType/car/from/8.1,54.1/to/8.3569,54.6102`. */
private const val ROUTE_SEARCH_PATH = "/routeSearch/"
private const val END_PATH = "/to/"

/** Waze's `/live-map/directions?to=ll.54.6102,8.3569` and OpenStreetMap's `/directions?from=…&to=…`. */
private const val DIRECTIONS_PAGE = "/directions"
private const val END_PARAMETER = "to"

/** The parameters that say where a way leads, with what stands between its stops: Yandex, OpenStreetMap, then the end alone. */
private val ROUTE_PARAMETERS = listOf("rtext" to "~", "route" to ";", "destination" to "~", "daddr" to "~")

/** Where a way starts, in the links of Google, Apple and OpenStreetMap. */
private val START_PARAMETERS = listOf("origin", "saddr", "from")

/** The place of a Google Maps page (`!3d54.6102!4d8.3569`); the `@` of the same link is only where the camera looks. */
private val GOOGLE_PLACE = Regex("""!3d(-?\d{1,3}\.\d+)!4d(-?\d{1,3}\.\d+)""")

private val SPLIT_PARAMETERS = listOf("mlat" to "mlon", "lat" to "lon", "lat" to "lng", "latitude" to "longitude")

/** From the ones that name a place to the ones that only say where the map looks. */
private val PAIR_PARAMETERS =
    listOf("whatshere[point]", "poi[point]", "pt", "coordinate", "query", "q", "center", "cp", "ll")

/** Too common a name to mean a place on any site. */
private val LONGITUDE_FIRST_HOSTS_PARAMETERS = listOf("text", "m")

/** A parameter that is a place: `54.6102,8.3569`, with a zoom or a label after it at most. */
private val PAIR_VALUE = Regex("""^\s*(?:loc:|ll\.)?\s*(-?\d{1,3}(?:\.\d+)?)\s*[,~ ]\s*(-?\d{1,3}(?:\.\d+)?)\s*(?:[,/~(].*)?$""")
private val GEO = Regex("""^geo:(-?\d{1,3}(?:\.\d+)?),(-?\d{1,3}(?:\.\d+)?)""", RegexOption.IGNORE_CASE)

/** Two exact numbers anywhere else: `/@54.6102,8.3569,13z`, `#map=13/54.6102/8.3569`. */
private val EXACT_PAIR = Regex("""(?:^|[^\d.])(-?\d{1,3}\.\d{3,})[,/~_ ]\s*(-?\d{1,3}\.\d{3,})""")

/** Yandex Maps and 2GIS write longitude first in their paths and in these parameters. */
private val LONGITUDE_FIRST_HOSTS =
    Regex("""^(?:https?://)?(?:[a-z0-9-]{1,63}\.){0,8}(?:yandex|2gis)\.[a-z.]+(?:[/:?]|$)""", RegexOption.IGNORE_CASE)
private val LONGITUDE_FIRST_PARAMETERS = setOf("whatshere[point]", "poi[point]", "pt", "ll", "m")
