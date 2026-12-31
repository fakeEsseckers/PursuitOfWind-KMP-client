package id.esseckers.pursuitofwind.core

import kotlin.time.Duration

/**
 * Which parts of the app are switched on. One instance is bound in Koin (`appModules`), so a part that is hidden is
 * hidden everywhere by one decision, and tests can turn it on.
 *
 * @property accountDeletion "Delete account" at the end of the Profile tab. On since the server has the
 * operation (`DELETE /v1/me`); before that a button that could only fail was worse than none.
 * @property windQuestionAfter how long after "Route" or "Share" the app may ask how the wind was; null, as in every
 * release, for "once the recommended window is over". An Android debug build sets it, so the question can be tried in a minute.
 */
internal data class AppFeatures(
    val accountDeletion: Boolean = true,
    val windQuestionAfter: Duration? = null,
)
