package io.github.esseckers.pursuitofwind.feature.profile.presentation.preview

import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.Profile
import io.github.esseckers.pursuitofwind.data.model.WindUnit
import io.github.esseckers.pursuitofwind.engine.model.RiderProfile
import io.github.esseckers.pursuitofwind.engine.model.SkillLevel
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.AlertsWish
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileEdit
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileState
import io.github.esseckers.pursuitofwind.feature.profile.presentation.viewmodel.ProfileReducer
import io.github.esseckers.pursuitofwind.feature.profile.presentation.viewmodel.ProfileResult

/**
 * States of the profile form for previews and UI tests: a new rider, the sample rider Alex (80 kg, intermediate,
 * kites 7 / 9 / 12 m², knots), a form with errors, a failed save, and the alerts switch on and blocked. They are built
 * by the real reducer, so they are what the app would show.
 */
internal object ProfilePreviewData {
    val alex =
        Profile(
            displayName = "Alex",
            own = RiderProfile(weightKg = 80.0, level = SkillLevel.INTERMEDIATE, quiverM2 = listOf(7.0, 9.0, 12.0)),
            windUnit = WindUnit.KNOTS,
        )

    val loading = ProfileState()

    /** A rider without a profile: an empty form with the defaults. */
    val empty = reduce(ProfileResult.Loaded(null))

    /** Alex's saved profile, nothing changed. */
    val saved = reduce(ProfileResult.Loaded(alex))

    /** Alex's profile with the weight changed, not saved yet. */
    val edited = reduce(ProfileResult.Loaded(alex), ProfileResult.Edited(ProfileEdit.Weight("78")))

    /** A new rider tried to continue without a name, with a weight out of range and a wind range upside down. */
    val invalid =
        reduce(
            ProfileResult.Loaded(null),
            ProfileResult.Edited(ProfileEdit.Weight("250")),
            ProfileResult.Edited(ProfileEdit.MinWind("25")),
            ProfileResult.Edited(ProfileEdit.MaxWind("15")),
            ProfileResult.Submitted,
        )

    /** Saving failed because the device is offline. */
    val saveFailed =
        reduce(
            ProfileResult.Loaded(alex),
            ProfileResult.Edited(ProfileEdit.Weight("78")),
            ProfileResult.Submitted,
            ProfileResult.SaveStarted,
            ProfileResult.SaveFinished(AppError.Network),
        )

    /** Saving right now. */
    val saving =
        reduce(
            ProfileResult.Loaded(alex),
            ProfileResult.Edited(ProfileEdit.Weight("78")),
            ProfileResult.Submitted,
            ProfileResult.SaveStarted,
        )

    /** Alex is told about new session windows. */
    val alertsOn = reduce(ProfileResult.Loaded(alex), ProfileResult.AlertsChosen(true), ProfileResult.NotificationsChecked(allowed = true))

    /** Alex asked to be told about new session windows, and the system does not show the app's notifications. */
    val alertsBlocked =
        reduce(
            ProfileResult.Loaded(alex),
            ProfileResult.AlertsWished(AlertsWish.REFUSED),
            ProfileResult.NotificationsChecked(allowed = false),
        )

    /** Alex rents kites where they are: no chips, one line, and the own kites stay in the form. */
    val rental = reduce(ProfileResult.Loaded(alex), ProfileResult.RentalKitesChanged(on = true))

    /** Alex was asked whether to delete the account. */
    val deleteAsked = reduce(ProfileResult.Loaded(alex), ProfileResult.DeleteAsked(mentionsCrew = false))

    /** The same while the crew is switched on: the dialog also says the rider leaves their crews. */
    val deleteAskedWithCrew = reduce(ProfileResult.Loaded(alex), ProfileResult.DeleteAsked(mentionsCrew = true))

    /** The request is on its way. */
    val deleting =
        reduce(ProfileResult.Loaded(alex), ProfileResult.DeleteAsked(mentionsCrew = false), ProfileResult.DeleteStarted)

    /** The device is offline: the dialog says so and the buttons are back. */
    val deleteFailed =
        reduce(
            ProfileResult.Loaded(alex),
            ProfileResult.DeleteAsked(mentionsCrew = false),
            ProfileResult.DeleteStarted,
            ProfileResult.DeleteFinished(AppError.Network),
        )

    private fun reduce(vararg results: ProfileResult): ProfileState = results.fold(ProfileState(), ProfileReducer::reduce)
}
