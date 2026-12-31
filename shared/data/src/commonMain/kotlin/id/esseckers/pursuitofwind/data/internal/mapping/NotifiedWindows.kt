package id.esseckers.pursuitofwind.data.internal.mapping

import id.esseckers.pursuitofwind.data.model.NotifiedWindow
import id.esseckers.pursuitofwind.engine.model.SpotId
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlin.time.Instant

// The windows the rider was told about, as the settings file keeps them: a JSON array, times in epoch seconds.

internal fun List<NotifiedWindow>.toStored(): String =
    toStoredArray { window ->
        buildJsonObject {
            put(SPOT, window.spotId.value)
            put(DATE, window.date.toString())
            put(START, window.start.epochSeconds)
            put(END, window.end.epochSeconds)
        }
    }

/** The windows in [stored]. The worst that follows from one that cannot be read is that it is announced a second time. */
internal fun notifiedWindows(stored: String): List<NotifiedWindow> =
    storedArray(stored, what = "The windows the rider was told about", entry = ::notifiedWindow)

private fun notifiedWindow(fields: JsonObject): NotifiedWindow? {
    val spot = fields.text(SPOT)?.takeIf { it.isNotBlank() }
    val date = fields.text(DATE)?.let(LocalDate.Formats.ISO::parseOrNull)
    val times = listOfNotNull(fields.seconds(START), fields.seconds(END)).map(Instant::fromEpochSeconds)
    return if (spot == null || date == null || times.size != 2) null else NotifiedWindow(SpotId(spot), date, times[0], times[1])
}

private const val SPOT = "spotId"
private const val DATE = "date"
private const val START = "start"
private const val END = "end"
