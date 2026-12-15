package io.github.esseckers.pursuitofwind.data.internal.mapping

import io.github.esseckers.pursuitofwind.contract.RiderProfileDto
import io.github.esseckers.pursuitofwind.data.model.Profile
import io.github.esseckers.pursuitofwind.engine.model.RiderProfile
import io.github.esseckers.pursuitofwind.engine.model.RidingHours
import io.github.esseckers.pursuitofwind.engine.model.WindSpeed
import kotlin.time.Duration.Companion.minutes

// DTO ↔ domain. DTOs never leave the data layer.

internal fun RiderProfileDto.toProfile(rentalKites: Boolean): Profile =
    Profile(
        displayName = displayName,
        own =
            RiderProfile(
                weightKg = weightKg,
                level = level.toModel(),
                quiverM2 = quiverM2,
                minWind = minWindMps?.let(::WindSpeed),
                maxWind = maxWindMps?.let(::WindSpeed),
                minSession = minSessionMinutes.minutes,
                maxDrive = maxDriveMinutes.minutes,
                ridingHours = RidingHours(fromHour = ridingFromHour, toHour = ridingToHour),
            ),
        windUnit = windUnit.toModel(),
        rentalKites = rentalKites,
    )

internal fun Profile.toDto(): RiderProfileDto =
    RiderProfileDto(
        displayName = displayName,
        weightKg = own.weightKg,
        level = own.level.toDto(),
        quiverM2 = own.quiverM2,
        minWindMps = own.minWind?.metersPerSecond,
        maxWindMps = own.maxWind?.metersPerSecond,
        minSessionMinutes = own.minSession.inWholeMinutes.toInt(),
        maxDriveMinutes = own.maxDrive.inWholeMinutes.toInt(),
        ridingFromHour = own.ridingHours.fromHour,
        ridingToHour = own.ridingHours.toHour,
        windUnit = windUnit.toDto(),
    )
