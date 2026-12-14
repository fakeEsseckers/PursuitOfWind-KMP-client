package io.github.esseckers.pursuitofwind.core

/**
 * Which parts of the app are switched on. One instance is bound in Koin (`appModules`), so a part that is hidden is
 * hidden everywhere by one decision, and tests can turn it on.
 *
 * @property crew crews, rides and seats: the Crew tab, invitation links, the ride offer and rides on Today, and the
 * crew line on Welcome. Off in the app for now; the code and its tests stay.
 * @property accountDeletion "Delete account" at the end of the Profile tab. Off until the server has the operation
 * (`DELETE /v1/me`): a button that can only fail is worse than none. The code and its tests stay.
 */
internal data class AppFeatures(
    val crew: Boolean = false,
    val accountDeletion: Boolean = false,
)
