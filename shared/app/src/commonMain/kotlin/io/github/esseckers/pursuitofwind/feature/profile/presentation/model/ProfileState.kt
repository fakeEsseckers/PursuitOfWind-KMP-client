package io.github.esseckers.pursuitofwind.feature.profile.presentation.model

import io.github.esseckers.pursuitofwind.core.ui.StepperUi
import io.github.esseckers.pursuitofwind.data.model.AppLanguage
import io.github.esseckers.pursuitofwind.data.model.Profile
import org.jetbrains.compose.resources.StringResource

/**
 * The MVI state of the profile form.
 *
 * @property loading true until the saved profile has been read; the form is filled from it once.
 * @property formVersion changes whenever the form's text changes from outside its text fields (filled from the saved
 *   profile, wind limits converted to a new unit). Text fields keep their own cursor and start over from the form when
 *   it changes.
 * @property minSession the minimum session stepper, in minutes; [maxDrive] likewise for the longest drive.
 * @property ridingFrom the stepper of the hour riding starts; [ridingTo] of the hour it ends.
 * @property errors what to fix, shown once the rider has tried to save.
 * @property validProfile the form as a profile, ready to save; null while a field needs fixing.
 * @property hasChanges whether the form differs from the saved profile (always true before there is one).
 * @property saveError why the last save failed; cleared when the rider edits the form or the next save starts.
 * @property language the app's language; it is not part of the draft and applies as soon as it is picked.
 * @property alerts whether the app tells the rider about new session windows; not part of the draft either.
 * @property rentalKites the rider rents kites where they are: the size chips give way to a line, and the rider's own
 *   kites stay in the draft. Not part of the draft, and applies as soon as it is switched.
 * @property deletion the dialog that asks whether to delete the account, null while it is closed.
 * @property inputs what the reducer computes the rest from. The view does not read it.
 */
internal data class ProfileState(
    val loading: Boolean = true,
    val form: ProfileForm = ProfileForm(),
    val formVersion: Int = 0,
    val kites: List<KiteChoice> = emptyList(),
    val minSession: StepperUi = ProfileLimits.MIN_SESSION_STEPS.stepper(form.minSessionMinutes),
    val maxDrive: StepperUi = ProfileLimits.MAX_DRIVE_STEPS.stepper(form.maxDriveMinutes),
    val ridingFrom: StepperUi = ProfileLimits.ridingFromSteps(form.ridingToHour).stepper(form.ridingFromHour),
    val ridingTo: StepperUi = ProfileLimits.ridingToSteps(form.ridingFromHour).stepper(form.ridingToHour),
    val errors: Map<ProfileField, ProfileError> = emptyMap(),
    val validProfile: Profile? = null,
    val hasChanges: Boolean = true,
    val saving: Boolean = false,
    val saveError: StringResource? = null,
    val language: AppLanguage = AppLanguage.SYSTEM,
    val alerts: AlertsUi = AlertsUi(),
    val rentalKites: Boolean = false,
    val deletion: AccountDeletionUi? = null,
    val inputs: ProfileInputs = ProfileInputs(),
)

/**
 * The switch that has the app tell the rider about new session windows.
 *
 * @property on the rider wants the alerts: the switch shows the rider's wish, so it can always be taken back.
 * @property blocked the rider wants them and the system does not show the app's notifications; only the system's
 *   settings change that.
 */
internal data class AlertsUi(
    val on: Boolean = false,
    val blocked: Boolean = false,
)

/**
 * The dialog "Delete account?".
 *
 * @property mentionsCrew the dialog also says the rider leaves their crews and the rides offered are cancelled; true
 *   while the crew is switched on.
 * @property deleting the request is on its way: the buttons give way to progress and the dialog cannot be dismissed.
 *   It stays so once the server confirmed, until the app leaves the screen.
 * @property failed the last attempt failed; the dialog says so and offers the buttons again.
 */
internal data class AccountDeletionUi(
    val mentionsCrew: Boolean,
    val deleting: Boolean = false,
    val failed: Boolean = false,
)

/** A wish for alerts that is not the stored choice yet. */
internal enum class AlertsWish {
    NONE,

    /** The rider turned the switch on and the system is being asked. */
    ASKING,

    /** The system said no. The wish stands until the system allows notifications or the rider turns the switch off. */
    REFUSED,
}

/**
 * The saved profile ([loaded] once it was read, even when there is none), and whether the rider has tried to save.
 *
 * @property alertsChosen the rider's stored choice to be told about new session windows.
 * @property notificationsAllowed whether the system shows the app's notifications, as last checked; null until then.
 * @property alertsWish the rider's wish for alerts while it is not the stored choice.
 * @property deleted the server confirmed the deletion of the account. Whatever the data says from here on (no profile,
 *   no alerts) is the account being gone, not news for the form, so the state stops following it.
 */
internal data class ProfileInputs(
    val saved: Profile? = null,
    val loaded: Boolean = false,
    val submitted: Boolean = false,
    val alertsChosen: Boolean = false,
    val notificationsAllowed: Boolean? = null,
    val alertsWish: AlertsWish = AlertsWish.NONE,
    val deleted: Boolean = false,
)

/** Where the form is shown: as the first step of onboarding, or as the Profile tab. */
internal enum class ProfileMode {
    /** "About you": back to Welcome, and "Continue" to the spots once saved. */
    SET_UP,

    /** "Profile": saved in place, with a short confirmation. */
    TAB,
}
