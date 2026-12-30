package id.esseckers.pursuitofwind.core.link

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import id.esseckers.pursuitofwind.core.platform.LinkLauncher
import id.esseckers.pursuitofwind.core.resources.Res
import id.esseckers.pursuitofwind.core.resources.link_failed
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

/** What the credit under the small maps does: opens the licence of their data ([MAP_SOURCE_LINK]), or says that it could not. */
@Composable
internal fun rememberMapSourceOpener(
    snackbarHostState: SnackbarHostState,
    launcher: LinkLauncher = koinInject(),
): () -> Unit {
    val open = rememberLinkOpener(snackbarHostState, stringResource(Res.string.link_failed), launcher)
    return remember(open) { { open(MAP_SOURCE_LINK) } }
}

/** Where OpenStreetMap says who made the map data and under which licence (ODbL); its guidelines ask for this link. */
internal const val MAP_SOURCE_LINK = "https://www.openstreetmap.org/copyright"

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
