package io.github.esseckers.pursuitofwind.core.link

import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import kotlin.math.abs

/**
 * The place in words and numbers, without a link; [text] is [plain]. A side of the world the rules cannot read makes no
 * place: without it the numbers would name a beach on the other side.
 */
internal fun placeInText(text: String): GeoPoint? {
    val written = withoutWords(text)
    return PREFIXED.places(written) { sidedPlace(it, written, letter = 1, numbers = 2) }
        ?: SUFFIXED.places(written) { sidedPlace(it, written, letter = 1 + ANGLE_GROUPS, numbers = 1) }
        ?: EXACT.places(written) { unsidedPlace(it, second = 2 + EXACT_GROUPS) { from -> number(it.groupValues[from]) } }
        ?: MINUTES.places(written) { unsidedPlace(it, second = 2 + ANGLE_GROUPS) { from -> angle(it, from) } }
        ?: WHOLE_TEXT.places(written) { latitudeFirst(number(it.groupValues[1]), number(it.groupValues[2])) }
}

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
 * [text] with "latitude" and "longitude" as [LATITUDE] and [LONGITUDE], and the sides of the world as their letters. The
 * Russian "широты" and "долготы" follow a side ("северной широты") and add nothing to it.
 */
private fun withoutWords(text: String): String =
    WORD.replace(text) { match ->
        val word = match.groupValues[1].lowercase()
        val sign = LABELS[word] ?: SIDE_WORDS[word]
        when {
            sign != null -> "$sign "
            word in AFTER_SIDE -> ""
            else -> match.value
        }
    }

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

/**
 * Two numbers whose signs say the side, or nothing does. Group 1 is the word before them, [second] the first group of the
 * second number, after the group of its label; the last group is the word after them. [read] makes a number of the groups
 * from one on.
 */
private fun unsidedPlace(
    match: MatchResult,
    second: Int,
    read: (from: Int) -> Double,
): GeoPoint? {
    val before = match.groupValues[1]
    val label = match.groupValues[second]
    val after = match.groupValues.last()
    val one = read(2)
    val other = read(second + 1)
    return when {
        before in SIDES_BEFORE || after in SIDES_AFTER -> null
        before.lowercase() in FOREIGN_SIDES || after.lowercase() in FOREIGN_SIDES -> null
        before == LONGITUDE || label == LATITUDE -> place(latitude = other, longitude = one)
        before == LATITUDE || label == LONGITUDE -> place(latitude = one, longitude = other)
        else -> latitudeFirst(one, other)
    }
}

/** The angle from group [from] on has minutes or the decimals of [EXACT_NUMBER], so it is not a time or a price. */
private fun isExact(
    match: MatchResult,
    from: Int,
): Boolean = match.groupValues[from + 1].isNotEmpty() || ALL_EXACT.matches(match.groupValues[from])

/** Degrees, minutes and seconds from group [from] on; the last two may be missing. Not a number when there are too many. */
private fun angle(
    match: MatchResult,
    from: Int,
): Double {
    val degrees = match.groupValues[from]
    val minutes = number(match.groupValues[from + 1].ifEmpty { "0" })
    val seconds = number(match.groupValues[from + 2].ifEmpty { "0" })
    if (minutes >= SIXTY || seconds >= SIXTY) return Double.NaN
    val size = abs(number(degrees)) + minutes / SIXTY + seconds / (SIXTY * SIXTY)
    return if (degrees.startsWith("-")) -size else size
}

/** [text] with a dot or, as many languages write it, a comma before the decimals. */
private fun number(text: String): Double = text.replace(',', '.').toDouble()

private const val MAX_LATITUDE = 90.0
private const val MAX_LONGITUDE = 180.0
private const val SIXTY = 60.0

private const val LATITUDE = "φ"
private const val LONGITUDE = "λ"
private val LABELS =
    listOf("latitude", "lat", "широта", "шир").associateWith { LATITUDE } +
        listOf("longitude", "long", "lon", "lng", "долгота", "долг").associateWith { LONGITUDE }
private val AFTER_SIDE = setOf("широты", "долготы")
private val SIDE_WORDS =
    mapOf("north" to "N", "south" to "S", "east" to "E", "west" to "W") +
        mapOf("северной" to "N", "южной" to "S", "восточной" to "E", "западной" to "W") +
        mapOf("северная" to "N", "южная" to "S", "восточная" to "E", "западная" to "W")

/** A word, with the punctuation a label ends with. */
private val WORD = Regex("""(\p{L}+)\.?\s?[:=]?\s?""")

/** Letters for the sides of the world: English, and Russian (север, юг, восток, запад) as in "с. ш." and "в. д.". */
internal val SIDES =
    mapOf('N' to 'N', 'S' to 'S', 'E' to 'E', 'W' to 'W') +
        mapOf('С' to 'N', 'с' to 'N', 'Ю' to 'S', 'ю' to 'S', 'В' to 'E', 'в' to 'E', 'З' to 'W', 'з' to 'W')

/**
 * What may be a side of the world next to two numbers that have none between them, and would change the place: south, west,
 * or longitude first. The small Russian "в" and "с" are "at" and "with" there.
 */
private val SIDES_BEFORE = setOf("S", "s", "E", "e", "W", "w", "O", "o", "Ю", "ю", "В", "З", "з")
private val SIDES_AFTER = setOf("N", "n", "S", "s", "W", "w", "O", "o", "С", "Ю", "ю", "З", "з")

/**
 * South, west and north in the languages of the coasts riders write from, and east where the word is nothing else. "Est"
 * and "este" are not here: they are "is" and "this" far more often.
 */
private val FOREIGN_SIDES =
    setOf("sur", "sul", "sud", "süd", "sued") +
        setOf("oeste", "ouest", "ovest") +
        setOf("norte", "nord") +
        setOf("ost", "osten", "leste")

/** Degrees, and optionally minutes and seconds: three groups. */
private const val ANGLE =
    """([+-]?\d{1,3}(?:[.,]\d+)?)\s?°?\s?(?:(\d{1,2}(?:[.,]\d+)?)\s?'\s?(?:(\d{1,2}(?:[.,]\d+)?)\s?(?:"|'')\s?)?)?"""
private const val ANGLE_GROUPS = 3

/** Degrees with the minutes that nothing but an angle has: the same three groups. */
private const val ANGLE_WITH_MINUTES =
    """([+-]?\d{1,3})\s?°\s?(\d{1,2}(?:[.,]\d+)?)\s?'\s?(?:(\d{1,2}(?:[.,]\d+)?)\s?(?:"|'')\s?)?"""

/** One capital letter, or the Russian abbreviation with its second letter: `N`, `С`, `с. ш.`. */
private const val SIDE = """([сюСЮ]\.?\s?[шШ]\.?|[взВЗ]\.?\s?[дД]\.?|[NSEWСЮВЗ])"""
private const val BETWEEN = """\s?[,;/|]?\s?"""

/**
 * A number with the decimals of a coordinate. Three are about a hundred metres: nobody writes a wind or a time like that.
 * After a comma it takes four, as `10,000` is ten thousand in English.
 */
internal const val EXACT_NUMBER = """([+-]?\d{1,3}(?:\.\d{3,}|,\d{4,}))"""
private const val EXACT_GROUPS = 1
private val ALL_EXACT = Regex(EXACT_NUMBER)

/** Not right after a digit or a separator, where the number would be the end of another one. */
private const val START = """(?:^|[^\d.,])"""

/** The same, with the word right before the number, which may be a label or a side of the world. */
private const val WORD_BEFORE = """(?:^|[^\d.,\p{L}])(?:(\p{L}+)\.?\s?)?"""
private const val WORD_AFTER = """(?:\s?°?\s?\(?(\p{L}+))?"""
private const val LABEL = """(?:([$LATITUDE$LONGITUDE])\s?)?"""

/** Not after a number, whose own letter the first one would be: `54.6102 N 8.3569 E`. */
private val PREFIXED = Regex("""(?:^|[^\d°'"\s])\s?$SIDE\s?$ANGLE$BETWEEN[$LATITUDE$LONGITUDE]?\s?$SIDE\s?$ANGLE""")
private val SUFFIXED = Regex("""$START$ANGLE\s?$SIDE$BETWEEN[$LATITUDE$LONGITUDE]?\s?$ANGLE\s?$SIDE""")
private val MINUTES = Regex("$WORD_BEFORE$ANGLE_WITH_MINUTES$BETWEEN$LABEL$ANGLE_WITH_MINUTES$WORD_AFTER")

/** Two exact numbers with a separator between them, and a label at most: `54.6102, 8.3569`, `lat 54.6102 lon 8.3569`. */
private val EXACT = Regex("""$WORD_BEFORE$EXACT_NUMBER(?:\s?°?\s?[,;/|]\s?|\s?°\s?|\s)$LABEL$EXACT_NUMBER$WORD_AFTER""")

/** A text of two numbers and nothing else. */
private val WHOLE_TEXT = Regex("""^\s?([+-]?\d{1,3}[.,]\d+)\s?°?\s?[,;\s]\s?([+-]?\d{1,3}[.,]\d+)\s?°?\s?$""")
