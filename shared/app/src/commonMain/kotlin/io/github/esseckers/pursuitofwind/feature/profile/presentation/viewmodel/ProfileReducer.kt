package io.github.esseckers.pursuitofwind.feature.profile.presentation.viewmodel

import io.github.esseckers.pursuitofwind.core.mvi.Reducer
import io.github.esseckers.pursuitofwind.core.ui.message
import io.github.esseckers.pursuitofwind.data.model.Profile
import io.github.esseckers.pursuitofwind.feature.profile.presentation.mapper.ProfileFormMapper
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.AccountDeletionUi
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.AlertsUi
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.AlertsWish
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileCheck
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileEdit
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileForm
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileInputs
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileLimits
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileState

/**
 * Folds each result into the form and recomputes what follows from it: the kite chips, the steppers, the errors once
 * the rider has tried to save, the profile to save, whether anything changed, and the alerts switch. The first [ProfileResult.Loaded]
 * fills the form; later ones (after a save) only update what the form is compared with, so a draft is never overwritten.
 */
internal object ProfileReducer : Reducer<ProfileState, ProfileResult> {
    override fun reduce(
        state: ProfileState,
        result: ProfileResult,
    ): ProfileState {
        val inputs = state.inputs
        // The account is gone: the data emits "nothing" until the app leaves the screen, and none of it is for the form.
        if (inputs.deleted) return state
        val next =
            when (result) {
                is ProfileResult.Loaded -> {
                    state.loaded(result.profile)
                }

                is ProfileResult.Edited -> {
                    val form = ProfileFormMapper.edit(state.form, result.edit)
                    // A new unit rewrites the wind limits; text fields must take the converted values.
                    val rewritten = result.edit is ProfileEdit.Units && form.windLimits() != state.form.windLimits()
                    // What the last save failed on is not said of a form that is no longer the one it tried to save.
                    state.copy(form = form, formVersion = if (rewritten) state.formVersion + 1 else state.formVersion, saveError = null)
                }

                ProfileResult.Submitted -> {
                    state.copy(inputs = inputs.copy(submitted = true))
                }

                ProfileResult.SaveStarted -> {
                    state.copy(saving = true, saveError = null)
                }

                is ProfileResult.LanguageChanged -> {
                    state.copy(language = result.language)
                }

                is ProfileResult.RentalKitesChanged -> {
                    state.copy(rentalKites = result.on)
                }

                is ProfileResult.Alerts -> {
                    state.copy(inputs = inputs.with(result))
                }

                is ProfileResult.Deletion -> {
                    state.with(result)
                }

                is ProfileResult.SaveFinished -> {
                    // The saved profile counts at once, before the cache emits it, so "Save" is not offered again meanwhile.
                    state.copy(
                        saving = false,
                        saveError = result.error?.message(),
                        inputs = inputs.copy(saved = result.saved ?: inputs.saved),
                    )
                }
            }
        return next.derived()
    }

    /**
     * The first saved profile fills the form, however late it comes from the server: then what the rider has typed
     * meanwhile stays ([ProfileFormMapper.formOf]). Later ones only update what the form is compared with.
     */
    private fun ProfileState.loaded(profile: Profile?): ProfileState {
        val filled =
            when {
                !inputs.loaded -> profile?.let(ProfileFormMapper::formOf) ?: ProfileForm()
                inputs.saved == null && profile != null -> ProfileFormMapper.formOf(profile, typed = form)
                else -> form
            }
        // Text fields start over only when there is new text for one of them.
        val rewritten = !inputs.loaded || filled.weightKg != form.weightKg || filled.windLimits() != form.windLimits()
        return copy(
            loading = false,
            form = filled,
            formVersion = if (rewritten) formVersion + 1 else formVersion,
            inputs = inputs.copy(saved = profile, loaded = true),
        )
    }

    private fun ProfileState.with(result: ProfileResult.Deletion): ProfileState =
        when (result) {
            ProfileResult.DeleteAsked -> {
                copy(deletion = AccountDeletionUi())
            }

            // A dialog that is deleting is not left until the request ends.
            ProfileResult.DeleteDismissed -> {
                if (deletion?.deleting == true) this else copy(deletion = null)
            }

            ProfileResult.DeleteStarted -> {
                copy(deletion = deletion?.copy(deleting = true, failed = false))
            }

            // Success keeps the dialog, deleting, until the navigation takes the screen away.
            is ProfileResult.DeleteFinished -> {
                if (result.error == null) {
                    copy(inputs = inputs.copy(deleted = true))
                } else {
                    copy(deletion = deletion?.copy(deleting = false, failed = true))
                }
            }
        }

    private fun ProfileForm.windLimits(): Pair<String, String> = minWind to maxWind

    /**
     * A wish ends when it becomes the stored choice. Nothing else the store or the system says ends it: the settings
     * file emits again whenever anything in it changes, and a wish the system refused must stand until the rider takes
     * it back.
     */
    private fun ProfileInputs.with(result: ProfileResult.Alerts): ProfileInputs =
        when (result) {
            is ProfileResult.AlertsChosen -> {
                copy(
                    alertsChosen = result.chosen,
                    alertsWish = if (result.chosen) AlertsWish.NONE else alertsWish,
                )
            }

            is ProfileResult.NotificationsChecked -> {
                copy(notificationsAllowed = result.allowed)
            }

            is ProfileResult.AlertsWished -> {
                copy(alertsWish = result.wish)
            }
        }

    /**
     * The switch shows what the rider wants, stored or not, so a tap can always take it back. It is blocked when the
     * system is known not to show notifications; not while the system is being asked, when its dialog is the answer.
     */
    private fun ProfileInputs.alerts(): AlertsUi {
        val wanted = alertsChosen || alertsWish != AlertsWish.NONE
        return AlertsUi(on = wanted, blocked = wanted && notificationsAllowed == false && alertsWish != AlertsWish.ASKING)
    }

    private fun ProfileState.derived(): ProfileState {
        val check = ProfileFormMapper.check(form)
        val valid = (check as? ProfileCheck.Valid)?.profile
        val saved = inputs.saved
        return copy(
            kites = ProfileFormMapper.kiteChoices(form).takeUnless { it == kites } ?: kites,
            minSession = ProfileLimits.MIN_SESSION_STEPS.stepper(form.minSessionMinutes),
            maxDrive = ProfileLimits.MAX_DRIVE_STEPS.stepper(form.maxDriveMinutes),
            ridingFrom = ProfileLimits.ridingFromSteps(form.ridingToHour).stepper(form.ridingFromHour),
            ridingTo = ProfileLimits.ridingToSteps(form.ridingFromHour).stepper(form.ridingToHour),
            errors = if (inputs.submitted) (check as? ProfileCheck.Invalid)?.errors.orEmpty() else emptyMap(),
            validProfile = valid,
            alerts = inputs.alerts(),
            // The same profile typed differently (`62,5` for 62.5 kg) is no change.
            hasChanges = saved == null || (form != ProfileFormMapper.formOf(saved) && valid != saved),
        )
    }
}
