package id.esseckers.pursuitofwind.data.internal.mapping

import co.touchlab.kermit.Logger
import id.esseckers.pursuitofwind.contract.ContractJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.longOrNull
import kotlin.time.Instant

// Lists the settings file keeps as JSON arrays of objects.

/** The array the settings file keeps for this list, each entry as [entry] writes it. */
internal fun <T> List<T>.toStoredArray(entry: (T) -> JsonObject): String = JsonArray(map(entry)).toString()

/**
 * The entries of the array in [stored]. One that [entry] cannot read is left out, and a value that cannot be read at all
 * is logged as [what] and empty.
 */
internal fun <T : Any> storedArray(
    stored: String,
    what: String,
    entry: (JsonObject) -> T?,
): List<T> =
    try {
        ContractJson.parseToJsonElement(stored).jsonArray.mapNotNull { (it as? JsonObject)?.let(entry) }
    } catch (
        // A SerializationException is one too.
        e: IllegalArgumentException,
    ) {
        Logger.withTag("Cache").w(e) { "$what cannot be read" }
        emptyList()
    }

internal fun JsonObject.text(name: String): String? = (get(name) as? JsonPrimitive)?.takeIf { it.isString }?.contentOrNull

internal fun JsonObject.seconds(name: String): Long? = (get(name) as? JsonPrimitive)?.longOrNull

internal fun JsonObject.number(name: String): Double? = (get(name) as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull

/** A time written as ISO-8601 text. */
internal fun JsonObject.instant(name: String): Instant? = text(name)?.let(Instant::parseOrNull)
