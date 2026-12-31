package id.esseckers.pursuitofwind.data.internal.mapping

import id.esseckers.pursuitofwind.contract.ContractJson
import id.esseckers.pursuitofwind.contract.WindAnswerDto
import id.esseckers.pursuitofwind.contract.WindReportDto
import id.esseckers.pursuitofwind.data.model.PlannedSession
import id.esseckers.pursuitofwind.data.model.WindAnswer
import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.engine.model.WindSpeed
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

// The sessions to ask the rider about and their answers on the way to the server, as the settings file keeps them.

internal fun PlannedSession.toReport(answer: WindAnswer): WindReportDto =
    WindReportDto(
        windowStart = start,
        windowEnd = end,
        windMinMps = windLow.metersPerSecond,
        windMaxMps = windHigh.metersPerSecond,
        answer = answer.toDto(),
    )

private fun WindAnswer.toDto(): WindAnswerDto =
    when (this) {
        WindAnswer.AS_FORECAST -> WindAnswerDto.AS_FORECAST
        WindAnswer.WEAKER -> WindAnswerDto.WEAKER
        WindAnswer.STRONGER -> WindAnswerDto.STRONGER
        WindAnswer.DID_NOT_RIDE -> WindAnswerDto.DID_NOT_RIDE
    }

internal fun plannedSessionsToStored(sessions: List<PlannedSession>): String =
    sessions.toStoredArray { session ->
        buildJsonObject {
            put(SPOT, session.spotId.value)
            put(START, session.start.toString())
            put(END, session.end.toString())
            put(WIND_LOW, session.windLow.metersPerSecond)
            put(WIND_HIGH, session.windHigh.metersPerSecond)
            put(ASK_AT, session.askAt.toString())
        }
    }

/** The sessions in [stored]. The rider is not asked about one that cannot be read. */
internal fun plannedSessions(stored: String): List<PlannedSession> =
    storedArray(stored, what = "The sessions to ask the rider about", entry = ::plannedSession)

private fun plannedSession(fields: JsonObject): PlannedSession? {
    val spot = fields.text(SPOT)?.takeIf { it.isNotBlank() }
    val times = listOf(START, END, ASK_AT).mapNotNull(fields::instant)
    val winds = listOf(WIND_LOW, WIND_HIGH).mapNotNull(fields::number).map(::WindSpeed)
    if (spot == null || times.size < TIMES || winds.size < 2) return null
    val (start, end, askAt) = times
    val (low, high) = winds
    return PlannedSession(SpotId(spot), start, end, windLow = low, windHigh = high, askAt = askAt)
}

internal fun unsentWindReportsToStored(reports: List<UnsentWindReport>): String =
    reports.toStoredArray { unsent ->
        buildJsonObject {
            put(SPOT, unsent.spotId.value)
            put(KEY, unsent.key)
            put(REPORT, ContractJson.encodeToJsonElement(WindReportDto.serializer(), unsent.report))
        }
    }

/** The answers in [stored]. One that cannot be read is lost: it would not reach the server either. */
internal fun unsentWindReports(stored: String): List<UnsentWindReport> =
    storedArray(stored, what = "The rider's answers about the wind", entry = ::unsentWindReport)

private fun unsentWindReport(fields: JsonObject): UnsentWindReport? {
    val spot = fields.text(SPOT)?.takeIf { it.isNotBlank() }
    val key = fields.text(KEY)
    val report = fields[REPORT]?.let { runCatching { ContractJson.decodeFromJsonElement(WindReportDto.serializer(), it) }.getOrNull() }
    return if (spot == null || key == null || report == null) null else UnsentWindReport(SpotId(spot), key, report)
}

private const val SPOT = "spotId"
private const val START = "start"
private const val END = "end"
private const val ASK_AT = "askAt"
private const val WIND_LOW = "windLowMps"
private const val WIND_HIGH = "windHighMps"
private const val KEY = "key"
private const val REPORT = "report"

/** The start, the end and when to ask. */
private const val TIMES = 3
