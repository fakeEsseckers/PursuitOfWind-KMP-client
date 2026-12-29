package io.github.esseckers.pursuitofwind.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import co.touchlab.kermit.Logger
import io.github.esseckers.pursuitofwind.data.repository.ProfileRepository
import kotlinx.coroutines.flow.catch
import org.koin.compose.koinInject

/**
 * Starts the app over at Welcome when a rider who is set up has no profile any more: the server has forgotten them, or
 * the account was deleted and the Profile screen that asked for it is gone. Without this the screens would stay, each
 * with an empty answer, until the next launch. A profile that was never read is not a lost one: only one that was there
 * and went, or that the server says does not exist.
 */
@Composable
internal fun StartOverWhenForgotten(
    navigator: Navigator,
    profiles: ProfileRepository = koinInject(),
) {
    LaunchedEffect(navigator, profiles) {
        var known = false
        profiles.profile
            .catch { failure -> Logger.withTag("AppNavigation").e(failure) { "Reading the profile failed" } }
            .collect { profile ->
                val forgotten = profile.value == null && (known || profile.updatedAt != null)
                known = profile.value != null
                if (forgotten && !navigator.settingUp) navigator.startOver()
            }
    }
}
