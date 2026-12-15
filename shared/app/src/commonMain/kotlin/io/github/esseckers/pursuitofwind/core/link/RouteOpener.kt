package io.github.esseckers.pursuitofwind.core.link

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import io.github.esseckers.pursuitofwind.core.platform.LinkLauncher
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.route_failed
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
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
    val scope = rememberCoroutineScope()
    val failed = stringResource(Res.string.route_failed)
    return remember(snackbarHostState, launcher, failed) {
        { destination ->
            if (!launcher.open(routeLink(destination))) {
                scope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(failed)
                }
            }
        }
    }
}
