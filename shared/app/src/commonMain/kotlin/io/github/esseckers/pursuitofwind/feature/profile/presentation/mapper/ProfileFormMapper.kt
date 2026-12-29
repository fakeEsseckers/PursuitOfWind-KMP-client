package io.github.esseckers.pursuitofwind.feature.profile.presentation.mapper

import io.github.esseckers.pursuitofwind.core.ui.formatTenths
import io.github.esseckers.pursuitofwind.data.model.Profile
import io.github.esseckers.pursuitofwind.data.model.WindUnit
import io.github.esseckers.pursuitofwind.engine.model.RiderProfile
import io.github.esseckers.pursuitofwind.engine.model.RidingHours
import io.github.esseckers.pursuitofwind.engine.model.WindSpeed
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.KiteChoice
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileCheck
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileEdit
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileError
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileField
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileForm
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileLimits
import kotlin.time.Duration.Companion.minutes

/** Pure rules of the profile form: filling it from a saved profile, applying an edit, and checking it. */
internal object ProfileFormMapper {
    private val WEIGHT_RANGE = ProfileLimits.WEIGHT_MIN_KG..ProfileLimits.WEIGHT_MAX_KG

    /** The form showing [profile] as saved. */
    fun formOf(profile: Profile): ProfileForm {
        val rider = profile.own
        val limitUnit = limitUnit(profile.windUnit)
        return ProfileForm(
            weightKg = formatTenths(rider.weightKg),
            level = rider.level,
            unit = profile.windUnit,
            kitesM2 = rider.quiverM2.toSet(),
            minSessionMinutes = rider.minSession.inWholeMinutes.toInt(),
            maxDriveMinutes = rider.maxDrive.inWholeMinutes.toInt(),
            ridingFromHour = rider.ridingHours.fromHour,
            ridingToHour = rider.ridingHours.toHour,
            minWind = rider.minWind?.let { formatTenths(it.valueIn(limitUnit)) }.orEmpty(),
            maxWind = rider.maxWind?.let { formatTenths(it.valueIn(limitUnit)) }.orEmpty(),
            minWindSpeed = rider.minWind,
            maxWindSpeed = rider.maxWind,
        )
    }

    /**
     * The form for a saved [profile] that arrives while the rider is already filling one in: what they have [typed] stays,
     * and everything they have not touched is as saved, never a default. Setting up does not show every field, so a
     * default in one of those would be saved over the rider's own choice unseen.
     */
    fun formOf(
        profile: Profile,
        typed: ProfileForm,
    ): ProfileForm {
        val saved = formOf(profile)
        val untouched = ProfileForm()

        fun <T> pick(field: (ProfileForm) -> T): T = field(typed).takeIf { it != field(untouched) } ?: field(saved)
        // The hours only make sense as a pair, and so do the wind limits and the unit they are written in.
        val (from, to) = pick { it.ridingFromHour to it.ridingToHour }
        val sameWind = typed.unit == untouched.unit && typed.minWind == untouched.minWind && typed.maxWind == untouched.maxWind
        return (if (sameWind) saved else typed).copy(
            weightKg = pick { it.weightKg },
            level = pick { it.level },
            kitesM2 = pick { it.kitesM2 },
            minSessionMinutes = pick { it.minSessionMinutes },
            maxDriveMinutes = pick { it.maxDriveMinutes },
            ridingFromHour = from,
            ridingToHour = to,
        )
    }

    /** [form] after [edit]. Text arrives already filtered by its field ([acceptsNumber]); steppers stop at their bounds. */
    fun edit(
        form: ProfileForm,
        edit: ProfileEdit,
    ): ProfileForm =
        when (edit) {
            is ProfileEdit.Weight -> {
                form.copy(weightKg = edit.text)
            }

            is ProfileEdit.Level -> {
                form.copy(level = edit.level)
            }

            is ProfileEdit.Units -> {
                withUnit(form, edit.unit)
            }

            is ProfileEdit.Kite -> {
                withKite(form, edit.sizeM2, edit.owned)
            }

            is ProfileEdit.MinSession -> {
                form.copy(
                    minSessionMinutes = ProfileLimits.MIN_SESSION_STEPS.next(form.minSessionMinutes, edit.step),
                )
            }

            is ProfileEdit.MaxDrive -> {
                form.copy(maxDriveMinutes = ProfileLimits.MAX_DRIVE_STEPS.next(form.maxDriveMinutes, edit.step))
            }

            is ProfileEdit.RidingFrom -> {
                form.copy(ridingFromHour = ProfileLimits.ridingFromSteps(form.ridingToHour).next(form.ridingFromHour, edit.step))
            }

            is ProfileEdit.RidingTo -> {
                form.copy(ridingToHour = ProfileLimits.ridingToSteps(form.ridingFromHour).next(form.ridingToHour, edit.step))
            }

            is ProfileEdit.MinWind -> {
                form.copy(minWind = edit.text, minWindSpeed = null)
            }

            is ProfileEdit.MaxWind -> {
                form.copy(maxWind = edit.text, maxWindSpeed = null)
            }
        }

    /** The kite sizes to offer: the common ones and the rider's own, in order. Unowned sizes are off once the quiver is full. */
    fun kiteChoices(form: ProfileForm): List<KiteChoice> {
        val full = form.kitesM2.size >= ProfileLimits.MAX_KITES
        return (ProfileLimits.KITE_SIZES_M2 + form.kitesM2).distinct().sorted().map { size ->
            val owned = size in form.kitesM2
            KiteChoice(sizeM2 = size, owned = owned, enabled = owned || !full)
        }
    }

    /** The profile to save, or every field that needs fixing. */
    fun check(form: ProfileForm): ProfileCheck {
        val errors = mutableMapOf<ProfileField, ProfileError>()
        val weight = parseNumber(form.weightKg)
        when (weight) {
            null -> errors[ProfileField.WEIGHT] = ProfileError.WEIGHT_MISSING
            !in WEIGHT_RANGE -> errors[ProfileField.WEIGHT] = ProfileError.WEIGHT_OUT_OF_RANGE
        }
        val (minWind, maxWind) = windLimits(form, errors)
        if (errors.isNotEmpty() || weight == null) return ProfileCheck.Invalid(errors)
        return ProfileCheck.Valid(
            Profile(
                own =
                    RiderProfile(
                        weightKg = weight,
                        level = form.level,
                        quiverM2 = form.kitesM2.sorted(),
                        minWind = (minWind as? WindLimit.Set)?.speed,
                        maxWind = (maxWind as? WindLimit.Set)?.speed,
                        minSession = form.minSessionMinutes.minutes,
                        maxDrive = form.maxDriveMinutes.minutes,
                        ridingHours = RidingHours(fromHour = form.ridingFromHour, toHour = form.ridingToHour),
                    ),
                windUnit = form.unit,
            ),
        )
    }

    /** The personal wind limits, each its exact speed or as typed; what is wrong with them goes into [errors]. */
    private fun windLimits(
        form: ProfileForm,
        errors: MutableMap<ProfileField, ProfileError>,
    ): Pair<WindLimit, WindLimit> {
        val limitUnit = limitUnit(form.unit)
        val minWind = form.minWindSpeed?.let { WindLimit.Set(it) } ?: parseLimit(form.minWind, limitUnit)
        val maxWind = form.maxWindSpeed?.let { WindLimit.Set(it) } ?: parseLimit(form.maxWind, limitUnit)
        if (minWind == WindLimit.Invalid) errors[ProfileField.MIN_WIND] = ProfileError.WIND_NOT_A_NUMBER
        if (maxWind == WindLimit.Invalid) errors[ProfileField.MAX_WIND] = ProfileError.WIND_NOT_A_NUMBER
        if (minWind is WindLimit.Set && maxWind is WindLimit.Set && minWind.speed >= maxWind.speed) {
            errors[ProfileField.MAX_WIND] = ProfileError.WIND_NOT_ABOVE_MIN
        }
        return minWind to maxWind
    }

    private fun withUnit(
        form: ProfileForm,
        unit: WindUnit,
    ): ProfileForm {
        val from = limitUnit(form.unit)
        val to = limitUnit(unit)
        val (minWind, minSpeed) = convert(form.minWind, form.minWindSpeed, from, to)
        val (maxWind, maxSpeed) = convert(form.maxWind, form.maxWindSpeed, from, to)
        return form.copy(unit = unit, minWind = minWind, maxWind = maxWind, minWindSpeed = minSpeed, maxWindSpeed = maxSpeed)
    }

    /**
     * A limit in [to] instead of [from], with the exact speed it stands for. The speed is the one it was written from, or
     * the typed number; text that is not a number stays as it is, for the rider to fix.
     */
    private fun convert(
        text: String,
        exact: WindSpeed?,
        from: WindUnit,
        to: WindUnit,
    ): Pair<String, WindSpeed?> {
        val speed = exact ?: (parseLimit(text, from) as? WindLimit.Set)?.speed
        val converted = if (from != to && speed != null) formatTenths(speed.valueIn(to)) else text
        return converted to speed
    }

    private fun withKite(
        form: ProfileForm,
        sizeM2: Double,
        owned: Boolean,
    ): ProfileForm =
        when {
            !owned -> form.copy(kitesM2 = form.kitesM2 - sizeM2)
            form.kitesM2.size >= ProfileLimits.MAX_KITES -> form
            else -> form.copy(kitesM2 = form.kitesM2 + sizeM2)
        }
}
