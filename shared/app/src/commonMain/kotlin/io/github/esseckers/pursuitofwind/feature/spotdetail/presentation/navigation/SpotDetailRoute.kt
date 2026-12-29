package io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.navigation

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.esseckers.pursuitofwind.core.link.placeMessage
import io.github.esseckers.pursuitofwind.core.link.rememberForecastSourceOpener
import io.github.esseckers.pursuitofwind.core.link.rememberMessageSharer
import io.github.esseckers.pursuitofwind.core.link.rememberRouteOpener
import io.github.esseckers.pursuitofwind.core.map.SpotMap
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.view.SpotDetailScreen
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.viewmodel.SpotDetailViewModel
import kotlinx.datetime.LocalDate
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Connects [SpotDetailScreen] to its [SpotDetailViewModel] for [spotId], opened at [date] (local to the spot) if given,
 * and to the platform's [map], which draws the preview. [onBack] leaves the screen; [onOpenMap] opens the map on this spot.
 * "Route" opens a maps app and, when none can, says so in a snackbar; "Share" opens the system's share sheet. No layout
 * here.
 */
@Composable
internal fun SpotDetailRoute(
    spotId: SpotId,
    date: LocalDate?,
    onBack: () -> Unit,
    onOpenMap: () -> Unit,
    modifier: Modifier = Modifier,
    map: SpotMap = koinInject(),
    viewModel: SpotDetailViewModel = koinViewModel { parametersOf(spotId, date) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val share = rememberMessageSharer()
    SpotDetailScreen(
        state = state,
        map = map,
        onIntent = viewModel::onIntent,
        onBack = onBack,
        onOpenMap = onOpenMap,
        onRoute = rememberRouteOpener(snackbarHostState),
        onShare = { name, location -> share { placeMessage(name, location) } },
        onOpenForecastSource = rememberForecastSourceOpener(snackbarHostState),
        modifier = modifier,
        snackbarHostState = snackbarHostState,
    )
}
