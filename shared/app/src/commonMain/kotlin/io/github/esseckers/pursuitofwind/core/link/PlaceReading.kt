package io.github.esseckers.pursuitofwind.core.link

import io.github.esseckers.pursuitofwind.data.model.GeoPoint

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

/** More than a message with a place needs; the rest of a longer text is not read. */
private const val MAX_TEXT = 4_000

private val SPACES = setOf('\u00A0', '\u2007', '\u2009', '\u202F', '\t')
private val MINUSES = setOf('\u2212', '\u2010', '\u2011', '\u2012', '\u2013')
private val MINUTE_SIGNS = setOf('\u2032', '\u2019', '\u2018', '\u02B9')
private val SECOND_SIGNS = setOf('\u2033', '\u201D', '\u201C', '\u02BA')
private val DEGREE_SIGNS = setOf('\u00BA', '\u02DA')
private val INVISIBLE =
    setOf('\u200B', '\u200E', '\u200F', '\u202A', '\u202B', '\u202C', '\u2066', '\u2067', '\u2068', '\u2069', '\uFEFF')

private val COORDINATE_SIGNS = setOf('.', ',', ';', '-', '+', '°', '\'', '"', 'ш', 'Ш', 'д', 'Д') + SIDES.keys

private val TWO_EXACT_NUMBERS = Regex("$EXACT_NUMBER\\D{1,16}?$EXACT_NUMBER")

/** With its scheme, or as a messenger shortens it: `maps.app.goo.gl/…`. */
private val LINK = Regex("""(?:https?://|geo:)\S+|(?:[a-z0-9-]+\.)+[a-z]{2,}/\S*""", RegexOption.IGNORE_CASE)
