package io.github.esseckers.pursuitofwind.feature.profile.presentation.model

import io.github.esseckers.pursuitofwind.data.model.AppLanguage

/** What the rider can ask of the profile form. */
internal sealed interface ProfileIntent {
    data class Edit(
        val edit: ProfileEdit,
    ) : ProfileIntent

    /**
     * The rider is setting up: look for a profile the server already has for this device. A phone that had the app before
     * is known there (ADR 0017), and an empty form would replace what was saved, also the fields it does not show.
     */
    data object FindSaved : ProfileIntent

    /** Check the form and save it; with nothing changed, only confirm. */
    data object Save : ProfileIntent

    /** Show the app in [language] from now on. */
    data class ChooseLanguage(
        val language: AppLanguage,
    ) : ProfileIntent

    /** Tell the rider about new session windows from now on, or stop. Turning it on asks the system first. */
    data class SetAlerts(
        val on: Boolean,
    ) : ProfileIntent

    /** The rider rents kites where they are, or stopped. Stored on this device at once; not part of the draft. */
    data class SetRentalKites(
        val on: Boolean,
    ) : ProfileIntent

    /**
     * Whether the system shows the app's notifications right now: its answer to [ProfileEffect.AskForNotifications],
     * and what it says each time the screen comes back, also from the system's own dialog or settings.
     */
    data class NotificationsChecked(
        val allowed: Boolean,
    ) : ProfileIntent

    data object OpenNotificationSettings : ProfileIntent

    /** The rider tapped "Delete account": ask before doing it. */
    data object AskToDeleteAccount : ProfileIntent

    /** The rider chose "Cancel" in the dialog. Does nothing while the deletion runs. */
    data object DismissDeleteDialog : ProfileIntent

    /** The rider chose "Delete" in the dialog. One request at a time; not while a save runs. */
    data object ConfirmDeleteAccount : ProfileIntent
}
