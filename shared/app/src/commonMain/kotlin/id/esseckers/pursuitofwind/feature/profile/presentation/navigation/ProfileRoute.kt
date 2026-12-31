package id.esseckers.pursuitofwind.feature.profile.presentation.navigation

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.esseckers.pursuitofwind.core.AppFeatures
import id.esseckers.pursuitofwind.core.CollectEffects
import id.esseckers.pursuitofwind.core.link.rememberPrivacyPolicyOpener
import id.esseckers.pursuitofwind.core.platform.BackgroundRefreshScheduler
import id.esseckers.pursuitofwind.core.platform.NotificationPermission
import id.esseckers.pursuitofwind.core.resources.Res
import id.esseckers.pursuitofwind.core.resources.profile_saved
import id.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileEffect
import id.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileIntent
import id.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileMode
import id.esseckers.pursuitofwind.feature.profile.presentation.view.ProfileScreen
import id.esseckers.pursuitofwind.feature.profile.presentation.viewmodel.ProfileViewModel
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/**
 * Connects [ProfileScreen] to its [ProfileViewModel]. In [ProfileMode.SET_UP], a saved profile moves on with
 * [onContinue] and [onBack] returns to Welcome; in [ProfileMode.TAB], it shows "Profile saved", and a deleted account
 * starts the app over with [onAccountDeleted]. The tab offers to delete the account only while that is switched on
 * ([AppFeatures.accountDeletion]). No layout here.
 *
 * The alerts about new session windows are offered where the device can check for them while the app is closed
 * ([BackgroundRefreshScheduler.available]). The system's say on notifications ([NotificationPermission]) is read each
 * time the screen comes back, so a change made in the system's settings shows at once, and asked for when the rider
 * turns the alerts on.
 */
@Composable
internal fun ProfileRoute(
    mode: ProfileMode,
    modifier: Modifier = Modifier,
    onContinue: () -> Unit = {},
    onBack: () -> Unit = {},
    onAccountDeleted: () -> Unit = {},
    viewModel: ProfileViewModel = koinViewModel(),
    scheduler: BackgroundRefreshScheduler = koinInject(),
    features: AppFeatures = koinInject(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val savedMessage = stringResource(Res.string.profile_saved)
    val notifications: NotificationPermission? = if (scheduler.available) koinInject() else null
    if (notifications != null) {
        LifecycleResumeEffect(notifications) {
            val check = scope.launch { viewModel.onIntent(ProfileIntent.NotificationsChecked(notifications.granted())) }
            onPauseOrDispose { check.cancel() }
        }
    }
    LaunchedEffect(viewModel, mode) { if (mode == ProfileMode.SET_UP) viewModel.onIntent(ProfileIntent.FindSaved) }
    CollectEffects(viewModel.effects) { effect ->
        when (effect) {
            ProfileEffect.Saved -> {
                when (mode) {
                    ProfileMode.SET_UP -> onContinue()
                    ProfileMode.TAB -> scope.launch { snackbarHostState.showSnackbar(savedMessage) }
                }
            }

            ProfileEffect.AccountDeleted -> {
                onAccountDeleted()
            }

            ProfileEffect.AskForNotifications -> {
                notifications?.let { scope.launch { viewModel.onIntent(ProfileIntent.NotificationsChecked(it.request())) } }
            }

            ProfileEffect.OpenNotificationSettings -> {
                notifications?.openSettings()
            }
        }
    }
    ProfileScreen(
        state = state,
        mode = mode,
        onIntent = viewModel::onIntent,
        onBack = onBack,
        onOpenPrivacyPolicy = rememberPrivacyPolicyOpener(snackbarHostState),
        snackbarHostState = snackbarHostState,
        alertsOffered = notifications != null,
        deletionOffered = features.accountDeletion,
        modifier = modifier,
    )
}
