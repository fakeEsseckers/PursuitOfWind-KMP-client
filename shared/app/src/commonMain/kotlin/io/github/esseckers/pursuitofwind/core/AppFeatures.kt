package io.github.esseckers.pursuitofwind.core

/**
 * Which parts of the app are switched on. One instance is bound in Koin (`appModules`), so a part that is hidden is
 * hidden everywhere by one decision, and tests can turn it on.
 *
 * @property accountDeletion "Delete account" at the end of the Profile tab. On since the server has the
 * operation (`DELETE /v1/me`); before that a button that could only fail was worse than none.
 */
internal data class AppFeatures(
    val accountDeletion: Boolean = true,
)
