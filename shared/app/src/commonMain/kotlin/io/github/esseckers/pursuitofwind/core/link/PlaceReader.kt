package io.github.esseckers.pursuitofwind.core.link

import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import kotlin.math.abs

/** What [readPlace] made of a text. */
internal sealed interface PlaceReading {
    /** The text names [point]. */
    data class Found(
        val point: GeoPoint,
    ) : PlaceReading

    /** Nothing written, or only the start of coordinates so far. */
    data object Unfinished : PlaceReading

    /** There is a link, and no coordinates in it or around it: a short link a maps app shares. */
    data object LinkWithoutPlace : PlaceReading

    /** Text without coordinates, or with numbers no place on Earth has. */
    data object NoPlace : PlaceReading
}

/**
 * Finds the place in [text]: coordinates in the forms maps write them, a link that carries them, or a whole message with
 * either, such as the one "Share" sends. The app never opens a link: a short one has to be followed over the network to
 * learn where it leads, so it is a [PlaceReading.LinkWithoutPlace].
 *
 * A link wins over the text around it, as it carries more decimals. Inside a longer text only what cannot be anything
 * else counts as coordinates: at least three decimals in both numbers, or degrees with minutes; so a wind of
 * `16.5, 21.5` in a message is not a place. A text that is nothing but two numbers needs one decimal in each.
 */
internal fun readPlace(text: String): PlaceReading {
    val plain = plain(text.take(MAX_TEXT))
    val links = LINK.findAll(plain).map { it.value }.toList()
    val around = links.fold(plain) { rest, link -> rest.replace(link, " ") }
    val point = links.firstNotNullOfOrNull(::placeInLink) ?: placeInText(around)
    return when {
        point != null -> PlaceReading.Found(point)
        links.isNotEmpty() -> PlaceReading.LinkWithoutPlace
        looksUnfinished(plain) -> PlaceReading.Unfinished
        else -> PlaceReading.NoPlace
    }
}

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

/** [text] with one kind of space, minus, quote and degree sign, and without the invisible marks messengers add. */
internal fun plain(text: String): String =
    buildString(text.length) {
        for (char in text) {
            when (char) {
                in SPACES -> append(' ')
                in MINUSES -> append('-')
                in MINUTE_SIGNS -> append('\'')
                in SECOND_SIGNS -> append('"')
                in DEGREE_SIGNS -> append('°')
                in INVISIBLE -> Unit
                else -> append(char)
            }
        }
    }

/** Digits and the signs of coordinates only: the rider is still typing them, or has not started. */
private fun looksUnfinished(text: String): Boolean =
    !TWO_EXACT_NUMBERS.containsMatchIn(text) && text.all { it.isDigit() || it.isWhitespace() || it in COORDINATE_SIGNS }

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

/** More than a message with a place needs; the rest of a longer text is not read. */
private const val MAX_TEXT = 4_000

private const val MAX_LATITUDE = 90.0
private const val MAX_LONGITUDE = 180.0
private const val MINUTES_IN_DEGREE = 60.0
private const val SECONDS_IN_DEGREE = 3_600.0

/** Three decimals of a degree are about a hundred metres: nobody writes a wind, a price or a time like that. */
private const val EXACT_DECIMALS = 3

private val SPACES = setOf('\u00A0', '\u2007', '\u2009', '\u202F', '\t')
private val MINUSES = setOf('\u2212', '\u2010', '\u2011', '\u2012', '\u2013')
private val MINUTE_SIGNS = setOf('\u2032', '\u2019', '\u2018', '\u02B9')
private val SECOND_SIGNS = setOf('\u2033', '\u201D', '\u201C', '\u02BA')
private val DEGREE_SIGNS = setOf('\u00BA', '\u02DA')
private val INVISIBLE =
    setOf('\u200B', '\u200E', '\u200F', '\u202A', '\u202B', '\u202C', '\u2066', '\u2067', '\u2068', '\u2069', '\uFEFF')

/** Letters for the sides of the world: English, and Russian (север, юг, восток, запад) as in "с. ш." and "в. д.". */
private val SIDES =
    mapOf('N' to 'N', 'S' to 'S', 'E' to 'E', 'W' to 'W') +
        mapOf('С' to 'N', 'с' to 'N', 'Ю' to 'S', 'ю' to 'S', 'В' to 'E', 'в' to 'E', 'З' to 'W', 'з' to 'W')
private val COORDINATE_SIGNS = setOf('.', ',', ';', '-', '+', '°', '\'', '"', 'ш', 'Ш', 'д', 'Д') + SIDES.keys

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
private const val EXACT_NUMBER = """([+-]?\d{1,3}[.,]\d{3,})"""

/** Not right after a digit or a separator, where the number would be the end of another one. */
private const val START = """(?:^|[^\d.,])"""

private val PREFIXED = Regex("$SIDE\\s*$ANGLE$BETWEEN$SIDE\\s*$ANGLE")
private val SUFFIXED = Regex("$START$ANGLE\\s*$SIDE$BETWEEN$ANGLE\\s*$SIDE")
private val MINUTES = Regex("$START$ANGLE_WITH_MINUTES$BETWEEN$ANGLE_WITH_MINUTES")

/** Two exact numbers with at most a word between them: `54.6102, 8.3569`, `lat 54.6102 lon 8.3569`. */
private val EXACT = Regex("$START$EXACT_NUMBER\\D{1,16}?$EXACT_NUMBER")
private val TWO_EXACT_NUMBERS = Regex("$EXACT_NUMBER\\D{1,16}?$EXACT_NUMBER")

/** A text of two numbers and nothing else. */
private val WHOLE_TEXT = Regex("""^\s*([+-]?\d{1,3}[.,]\d+)\s*°?\s*[,;\s]\s*([+-]?\d{1,3}[.,]\d+)\s*°?\s*$""")

/** With its scheme, or as a messenger shortens it: `maps.app.goo.gl/…`. */
private val LINK = Regex("""(?:https?://|geo:)\S+|(?:[a-z0-9-]+\.)+[a-z]{2,}/\S*""", RegexOption.IGNORE_CASE)
