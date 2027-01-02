package id.esseckers.pursuitofwind.core.link

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import id.esseckers.pursuitofwind.core.platform.LinkLauncher
import id.esseckers.pursuitofwind.core.resources.Res
import id.esseckers.pursuitofwind.core.resources.link_failed
import id.esseckers.pursuitofwind.core.resources.privacy_policy_link
import id.esseckers.pursuitofwind.core.resources.route_failed
import id.esseckers.pursuitofwind.data.model.GeoPoint
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

/**
 * What "Route" does on a screen: opens the way to a place in a maps app ([routeLink], through [launcher]), and when nothing
 * can open it, says so in [snackbarHostState]. Only the place's own coordinates leave the app; where the rider is stays
 * on the device.
 */
@Composable
internal fun rememberRouteOpener(
    snackbarHostState: SnackbarHostState,
    launcher: LinkLauncher = koinInject(),
): (GeoPoint) -> Unit {
    val open = rememberLinkOpener(snackbarHostState, stringResource(Res.string.route_failed), launcher)
    return remember(open) { { destination -> open(routeLink(destination)) } }
}

/**
 * What the credit under a forecast does on a screen: opens the site of the forecast's source ([FORECAST_SOURCE_LINK],
 * through [launcher]), and when nothing can open it, says so in [snackbarHostState].
 */
@Composable
internal fun rememberForecastSourceOpener(
    snackbarHostState: SnackbarHostState,
    launcher: LinkLauncher = koinInject(),
): () -> Unit {
    val open = rememberLinkOpener(snackbarHostState, stringResource(Res.string.link_failed), launcher)
    return remember(open) { { open(FORECAST_SOURCE_LINK) } }
}

/**
 * What the privacy policy's line on Welcome and its button in the Profile tab do: opens the page with it in the app's
 * language, through [launcher], and when nothing can open it, says so in [snackbarHostState]. The pages are
 * `docs/privacy-policy*.md` of this repository on its main branch, so a change of the text needs no release; moving the
 * files does.
 */
@Composable
internal fun rememberPrivacyPolicyOpener(
    snackbarHostState: SnackbarHostState,
    launcher: LinkLauncher = koinInject(),
): () -> Unit {
    val open = rememberLinkOpener(snackbarHostState, stringResource(Res.string.link_failed), launcher)
    val page = stringResource(Res.string.privacy_policy_link)
    return remember(open, page) { { open(page) } }
}

/**
 * The site of the forecast's source. Its licence (CC BY 4.0) asks for a link to it next to the data, so the app names
 * the source where it shows a forecast. The server reads the forecast there; when the server's source changes, so does this.
 */
internal const val FORECAST_SOURCE_LINK = "https://open-meteo.com/"

/** Opens a link through [launcher]; when nothing can open it, [failed] replaces whatever [snackbarHostState] shows. */
@Composable
private fun rememberLinkOpener(
    snackbarHostState: SnackbarHostState,
    failed: String,
    launcher: LinkLauncher,
): (String) -> Unit {
    val scope = rememberCoroutineScope()
    return remember(snackbarHostState, launcher, failed) {
        { link ->
            if (!launcher.open(link)) {
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(failed)
                }
            }
        }
    }
}
