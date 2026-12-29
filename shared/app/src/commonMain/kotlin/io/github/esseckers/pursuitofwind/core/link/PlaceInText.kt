package io.github.esseckers.pursuitofwind.core.link

import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import kotlin.math.abs

/** The place in words and numbers, without a link. */
internal fun placeInText(text: String): GeoPoint? =
    PREFIXED.places(text) { sidedPlace(it, text, letter = 1, numbers = 2) }
        ?: SUFFIXED.places(text) { sidedPlace(it, text, letter = 1 + ANGLE_GROUPS, numbers = 1) }
        ?: EXACT.places(text) { latitudeFirst(number(it.groupValues[1]), number(it.groupValues[2])) }
        ?: MINUTES.places(text) { latitudeFirst(angle(it, 1), angle(it, 1 + ANGLE_GROUPS)) }
        ?: WHOLE_TEXT.places(text) { latitudeFirst(number(it.groupValues[1]), number(it.groupValues[2])) }

/** The first match that [read] makes a place of. */
internal fun Regex.places(
    text: String,
    read: (MatchResult) -> GeoPoint?,
): GeoPoint? = findAll(text).firstNotNullOfOrNull(read)

/** Latitude comes first, as in every maps app, unless only the other order makes a place. */
internal fun latitudeFirst(
    first: Double,
    second: Double,
): GeoPoint? = place(first, second) ?: place(second, first)

/** The place at [latitude] and [longitude]; null when there is none. */
internal fun place(
    latitude: Double,
    longitude: Double,
): GeoPoint? = if (abs(latitude) <= MAX_LATITUDE && abs(longitude) <= MAX_LONGITUDE) GeoPoint(latitude, longitude) else null

/**
 * Two angles, each with a letter for its side of the world, in either order: `54°36'37"N 8°21'25"E`. [letter] and
 * [numbers] are the first groups of the first angle's letter and numbers; the second angle's come after all of them.
 */
private fun sidedPlace(
    match: MatchResult,
    text: String,
    letter: Int,
    numbers: Int,
): GeoPoint? {
    val next = 1 + ANGLE_GROUPS
    val whole = match.value.trim() == text.trim()
    if (!whole && !(isExact(match, numbers) && isExact(match, numbers + next))) return null
    val sides =
        listOf(letter to numbers, letter + next to numbers + next)
            .associate { (side, angle) -> SIDES[match.groupValues[side].first()] to abs(angle(match, angle)) }
    val latitude = sides['N'] ?: sides['S']?.let { -it }
    val longitude = sides['E'] ?: sides['W']?.let { -it }
    return if (latitude != null && longitude != null) place(latitude, longitude) else null
}

/** The angle from group [from] on has minutes or at least three decimals, so it is a coordinate and not a time or a price. */
private fun isExact(
    match: MatchResult,
    from: Int,
): Boolean = match.groupValues[from + 1].isNotEmpty() || match.groupValues[from].substringAfter('.', "").length >= EXACT_DECIMALS

/** Degrees, minutes and seconds from group [from] on; the last two may be missing. */
private fun angle(
    match: MatchResult,
    from: Int,
): Double {
    val degrees = match.groupValues[from]
    val minutes = match.groupValues[from + 1].ifEmpty { "0" }
    val seconds = match.groupValues[from + 2].ifEmpty { "0" }
    val size = abs(number(degrees)) + number(minutes) / MINUTES_IN_DEGREE + number(seconds) / SECONDS_IN_DEGREE
    return if (degrees.startsWith("-")) -size else size
}

/** [text] with a dot or, as many languages write it, a comma before the decimals. */
private fun number(text: String): Double = text.replace(',', '.').toDouble()

private const val MAX_LATITUDE = 90.0
private const val MAX_LONGITUDE = 180.0
private const val MINUTES_IN_DEGREE = 60.0
private const val SECONDS_IN_DEGREE = 3_600.0

/** Three decimals of a degree are about a hundred metres: nobody writes a wind, a price or a time like that. */
private const val EXACT_DECIMALS = 3

/** Letters for the sides of the world: English, and Russian (север, юг, восток, запад) as in "с. ш." and "в. д.". */
internal val SIDES =
    mapOf('N' to 'N', 'S' to 'S', 'E' to 'E', 'W' to 'W') +
        mapOf('С' to 'N', 'с' to 'N', 'Ю' to 'S', 'ю' to 'S', 'В' to 'E', 'в' to 'E', 'З' to 'W', 'з' to 'W')

/** Degrees, and optionally minutes and seconds: three groups. */
private const val ANGLE =
    """([+-]?\d{1,3}(?:[.,]\d+)?)\s*°?\s*(?:(\d{1,2}(?:[.,]\d+)?)\s*'\s*(?:(\d{1,2}(?:[.,]\d+)?)\s*(?:"|'')\s*)?)?"""
private const val ANGLE_GROUPS = 3

/** Degrees with the minutes that nothing but an angle has: the same three groups. */
private const val ANGLE_WITH_MINUTES =
    """([+-]?\d{1,3})\s*°\s*(\d{1,2}(?:[.,]\d+)?)\s*'\s*(?:(\d{1,2}(?:[.,]\d+)?)\s*(?:"|'')\s*)?"""

/** One capital letter, or the Russian abbreviation with its second letter: `N`, `С`, `с. ш.`. */
private const val SIDE = """([сюСЮ]\.?\s?[шШ]\.?|[взВЗ]\.?\s?[дД]\.?|[NSEWСЮВЗ])"""
private const val BETWEEN = """\s*[,;/]?\s*"""
internal const val EXACT_NUMBER = """([+-]?\d{1,3}[.,]\d{3,})"""

/** Not right after a digit or a separator, where the number would be the end of another one. */
private const val START = """(?:^|[^\d.,])"""

private val PREFIXED = Regex("$SIDE\\s*$ANGLE$BETWEEN$SIDE\\s*$ANGLE")
private val SUFFIXED = Regex("$START$ANGLE\\s*$SIDE$BETWEEN$ANGLE\\s*$SIDE")
private val MINUTES = Regex("$START$ANGLE_WITH_MINUTES$BETWEEN$ANGLE_WITH_MINUTES")

/** Two exact numbers with at most a word between them: `54.6102, 8.3569`, `lat 54.6102 lon 8.3569`. */
private val EXACT = Regex("$START$EXACT_NUMBER\\D{1,16}?$EXACT_NUMBER")

/** A text of two numbers and nothing else. */
private val WHOLE_TEXT = Regex("""^\s*([+-]?\d{1,3}[.,]\d+)\s*°?\s*[,;\s]\s*([+-]?\d{1,3}[.,]\d+)\s*°?\s*$""")
