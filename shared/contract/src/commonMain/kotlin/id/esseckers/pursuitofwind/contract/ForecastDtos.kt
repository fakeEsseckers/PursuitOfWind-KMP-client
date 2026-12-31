package id.esseckers.pursuitofwind.contract

import kotlinx.serialization.Serializable
import kotlin.time.Instant

@Serializable
public enum class ThunderRiskDto {
    LOW,
    MEDIUM,
    HIGH,
}

/** One weather model's wind for one hour, in m/s; [bearingDeg] is where the wind blows from. */
@Serializable
public data class ModelWindDto(
    val model: String,
    val meanMps: Double,
    val gustMps: Double,
    val bearingDeg: Double,
)

@Serializable
public data class ForecastHourDto(
    val start: Instant,
    val models: List<ModelWindDto>,
    val precipitationMm: Double,
    val temperatureC: Double,
    val thunderRisk: ThunderRiskDto,
    val isDaylight: Boolean,
)

/** `GET /v1/spots/{spotId}/forecast`. */
@Serializable
public data class SpotForecastDto(
    val spotId: String,
    val generatedAt: Instant,
    val hours: List<ForecastHourDto>,
)

/** How the wind was against the forecast; [DID_NOT_RIDE] says nothing about it. */
@Serializable
public enum class WindAnswerDto {
    AS_FORECAST,
    WEAKER,
    STRONGER,
    DID_NOT_RIDE,
}

/**
 * `POST /v1/spots/{spotId}/wind-reports`: what the app recommended at the spot, the window and the lowest and highest
 * mean wind it showed for it, and what the rider said afterwards.
 */
@Serializable
public data class WindReportDto(
    val windowStart: Instant,
    val windowEnd: Instant,
    val windMinMps: Double,
    val windMaxMps: Double,
    val answer: WindAnswerDto,
)
