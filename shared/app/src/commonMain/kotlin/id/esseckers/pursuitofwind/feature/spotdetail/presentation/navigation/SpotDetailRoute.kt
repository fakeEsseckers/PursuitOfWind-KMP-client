package id.esseckers.pursuitofwind.feature.spotdetail.presentation.navigation

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.esseckers.pursuitofwind.core.link.placeMessage
import id.esseckers.pursuitofwind.core.link.rememberForecastSourceOpener
import id.esseckers.pursuitofwind.core.link.rememberMessageSharer
import id.esseckers.pursuitofwind.core.link.rememberRouteOpener
import id.esseckers.pursuitofwind.core.map.SpotMap
import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.feature.spotdetail.presentation.view.SpotDetailScreen
import id.esseckers.pursuitofwind.feature.spotdetail.presentation.viewmodel.SpotDetailViewModel
import kotlinx.datetime.LocalDate
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Connects [SpotDetailScreen] to its [SpotDetailViewModel] for [spotId], opened at [date] (local to the spot) if given,
 * and to the platform's [map], which draws the preview. [onBack] leaves the screen; [onOpenMap] opens the map on this spot.
 * "Route" opens a maps app and, when none can, says so in a snackbar; "Share" opens the system's share sheet. Both call
 * [onPlanned] with the day on screen, if there is one: the rider is going there. No layout here.
 */
@Composable
internal fun SpotDetailRoute(
    spotId: SpotId,
    date: LocalDate?,
    onBack: () -> Unit,
    onOpenMap: () -> Unit,
    onPlanned: (LocalDate?) -> Unit,
    modifier: Modifier = Modifier,
    map: SpotMap = koinInject(),
    viewModel: SpotDetailViewModel = koinViewModel { parametersOf(spotId, date) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val share = rememberMessageSharer()
    val openRoute = rememberRouteOpener(snackbarHostState)
    SpotDetailScreen(
        state = state,
        map = map,
        onIntent = viewModel::onIntent,
        onBack = onBack,
        onOpenMap = onOpenMap,
        onRoute = { destination ->
            openRoute(destination)
            onPlanned(state.date)
        },
        onShare = { name, location ->
            share { placeMessage(name, location) }
            onPlanned(state.date)
        },
        onOpenForecastSource = rememberForecastSourceOpener(snackbarHostState),
        modifier = modifier,
        snackbarHostState = snackbarHostState,
    )
}
