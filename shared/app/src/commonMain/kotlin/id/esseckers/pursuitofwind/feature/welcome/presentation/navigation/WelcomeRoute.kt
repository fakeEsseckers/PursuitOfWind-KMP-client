package id.esseckers.pursuitofwind.feature.welcome.presentation.navigation

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import id.esseckers.pursuitofwind.core.link.rememberPrivacyPolicyOpener
import id.esseckers.pursuitofwind.feature.welcome.presentation.view.WelcomeScreen

/** Gives [WelcomeScreen] what opens the privacy policy, and the message for when nothing can. No layout here. */
@Composable
internal fun WelcomeRoute(
    onGetStarted: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val snackbarHostState = remember { SnackbarHostState() }
    WelcomeScreen(
        onGetStarted = onGetStarted,
        onOpenPrivacyPolicy = rememberPrivacyPolicyOpener(snackbarHostState),
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}
