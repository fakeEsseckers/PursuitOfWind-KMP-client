package io.github.esseckers.pursuitofwind.core.ui

import androidx.compose.runtime.Composable
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.reason_cold
import io.github.esseckers.pursuitofwind.core.resources.reason_dark
import io.github.esseckers.pursuitofwind.core.resources.reason_day_dark_later
import io.github.esseckers.pursuitofwind.core.resources.reason_day_dark_today
import io.github.esseckers.pursuitofwind.core.resources.reason_day_outside_riding_hours
import io.github.esseckers.pursuitofwind.core.resources.reason_direction_unrideable
import io.github.esseckers.pursuitofwind.core.resources.reason_gusty
import io.github.esseckers.pursuitofwind.core.resources.reason_offshore_danger
import io.github.esseckers.pursuitofwind.core.resources.reason_outside_riding_hours
import io.github.esseckers.pursuitofwind.core.resources.reason_overpowered_for_quiver
import io.github.esseckers.pursuitofwind.core.resources.reason_overpowered_renting
import io.github.esseckers.pursuitofwind.core.resources.reason_rain
import io.github.esseckers.pursuitofwind.core.resources.reason_thunderstorm
import io.github.esseckers.pursuitofwind.core.resources.reason_too_far
import io.github.esseckers.pursuitofwind.core.resources.reason_too_light
import io.github.esseckers.pursuitofwind.core.resources.reason_too_strong
import io.github.esseckers.pursuitofwind.core.resources.reason_underpowered_for_quiver
import io.github.esseckers.pursuitofwind.core.resources.reason_underpowered_renting
import io.github.esseckers.pursuitofwind.core.resources.reason_window_too_short
import io.github.esseckers.pursuitofwind.core.resources.unit_beaufort
import io.github.esseckers.pursuitofwind.core.resources.unit_kilometers_per_hour
import io.github.esseckers.pursuitofwind.core.resources.unit_knots
import io.github.esseckers.pursuitofwind.core.resources.unit_meters_per_second
import io.github.esseckers.pursuitofwind.core.resources.wind_range
import io.github.esseckers.pursuitofwind.core.resources.wind_single
import io.github.esseckers.pursuitofwind.data.model.WindUnit
import io.github.esseckers.pursuitofwind.engine.model.Reason
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

/**
 * Why an hour is not a GO, in plain words. With [rentalKites] the two reasons about the rider's kites speak of the sizes
 * there are to rent: every common size counts as the rider's then (`Profile.rider`), so "your kites" would name kites
 * the rider never chose.
 */
internal fun reasonLabel(
    reason: Reason,
    rentalKites: Boolean,
): StringResource =
    when {
        rentalKites && reason == Reason.OVERPOWERED_FOR_QUIVER -> Res.string.reason_overpowered_renting
        rentalKites && reason == Reason.UNDERPOWERED_FOR_QUIVER -> Res.string.reason_underpowered_renting
        else -> ownKitesReasonLabel(reason)
    }

@Suppress("CyclomaticComplexMethod") // One branch per reason: the exhaustive when keeps a new reason from going without copy.
private fun ownKitesReasonLabel(reason: Reason): StringResource =
    when (reason) {
        Reason.THUNDERSTORM -> Res.string.reason_thunderstorm
        Reason.OFFSHORE_DANGER -> Res.string.reason_offshore_danger
        Reason.DARK -> Res.string.reason_dark
        Reason.OUTSIDE_RIDING_HOURS -> Res.string.reason_outside_riding_hours
        Reason.TOO_STRONG -> Res.string.reason_too_strong
        Reason.OVERPOWERED_FOR_QUIVER -> Res.string.reason_overpowered_for_quiver
        Reason.GUSTY -> Res.string.reason_gusty
        Reason.DIRECTION_UNRIDEABLE -> Res.string.reason_direction_unrideable
        Reason.TOO_LIGHT -> Res.string.reason_too_light
        Reason.UNDERPOWERED_FOR_QUIVER -> Res.string.reason_underpowered_for_quiver
        Reason.RAIN -> Res.string.reason_rain
        Reason.COLD -> Res.string.reason_cold
        Reason.TOO_FAR -> Res.string.reason_too_far
        Reason.WINDOW_TOO_SHORT -> Res.string.reason_window_too_short
    }

/**
 * Why a day is not a GO, in plain words. A day is OUTSIDE_RIDING_HOURS only when its wind was good outside the riding
 * hours, so it says that. A day is DARK when none of its hours is daylight: today that is the evening (an hour counts
 * as daylight only when it ends 30 minutes before sunset, and the forecast starts at the current hour), so it says it
 * is too late; another date has no daylight hour among those fetched for it, so it says the forecast has none yet.
 * Every other reason reads as for an hour, [rentalKites] included.
 */
internal fun dayReasonLabel(
    reason: Reason,
    isToday: Boolean,
    rentalKites: Boolean,
): StringResource =
    when {
        reason == Reason.OUTSIDE_RIDING_HOURS -> Res.string.reason_day_outside_riding_hours
        reason == Reason.DARK && isToday -> Res.string.reason_day_dark_today
        reason == Reason.DARK -> Res.string.reason_day_dark_later
        else -> reasonLabel(reason, rentalKites)
    }

internal fun windUnitLabel(unit: WindUnit): StringResource =
    when (unit) {
        WindUnit.KNOTS -> Res.string.unit_knots
        WindUnit.METERS_PER_SECOND -> Res.string.unit_meters_per_second
        WindUnit.KILOMETERS_PER_HOUR -> Res.string.unit_kilometers_per_hour
        WindUnit.BEAUFORT -> Res.string.unit_beaufort
    }

/** `18–22 kn`, or `20 kn` when both ends are the same. */
@Composable
internal fun windRangeText(
    low: Int,
    high: Int,
    unit: WindUnit,
): String {
    val unitLabel = stringResource(windUnitLabel(unit))
    return when (low) {
        high -> stringResource(Res.string.wind_single, low, unitLabel)
        else -> stringResource(Res.string.wind_range, low, high, unitLabel)
    }
}

/** [windRangeText] for text the app writes outside its screens, such as a message to a friend. */
internal suspend fun windRangeMessage(
    low: Int,
    high: Int,
    unit: WindUnit,
): String {
    val unitLabel = getString(windUnitLabel(unit))
    return when (low) {
        high -> getString(Res.string.wind_single, low, unitLabel)
        else -> getString(Res.string.wind_range, low, high, unitLabel)
    }
}
