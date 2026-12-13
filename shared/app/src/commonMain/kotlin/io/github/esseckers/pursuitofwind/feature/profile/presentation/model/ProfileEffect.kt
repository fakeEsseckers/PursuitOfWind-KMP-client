package io.github.esseckers.pursuitofwind.feature.profile.presentation.model

/** One-off events of the profile form, handled by the app outside the screen. */
internal sealed interface ProfileEffect {
    /** The profile is saved (or was already saved as shown). */
    data object Saved : ProfileEffect

    /** Ask the system to let the app's notifications through; the answer comes back as an intent. */
    data object AskForNotifications : ProfileEffect

    /** Open the system's settings of the app's notifications. */
    data object OpenNotificationSettings : ProfileEffect

    /** The account is deleted and the device has forgotten the rider: the app starts over from Welcome. */
    data object AccountDeleted : ProfileEffect
}
