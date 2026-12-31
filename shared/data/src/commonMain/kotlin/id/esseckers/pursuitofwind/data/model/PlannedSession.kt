package id.esseckers.pursuitofwind.data.model

import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.engine.model.WindSpeed
import kotlin.time.Instant

/**
 * A session window the rider set out for (they opened the way to [spotId] or shared it), kept to ask them afterwards how
 * the wind was: when the app said they could ride, from [start] to [end], and the lowest and highest mean wind it showed
 * for that time. The question is due at [askAt].
 */
public data class PlannedSession(
    val spotId: SpotId,
    val start: Instant,
    val end: Instant,
    val windLow: WindSpeed,
    val windHigh: WindSpeed,
    val askAt: Instant,
) {
    /** Whether this and [other] share some time: a rider can be at only one of them. */
    public fun overlaps(other: PlannedSession): Boolean = start < other.end && other.start < end
}

/** How the wind was against the forecast. */
public enum class WindAnswer {
    AS_FORECAST,
    WEAKER,
    STRONGER,

    /** The rider did not go, so they cannot say. */
    DID_NOT_RIDE,
}
