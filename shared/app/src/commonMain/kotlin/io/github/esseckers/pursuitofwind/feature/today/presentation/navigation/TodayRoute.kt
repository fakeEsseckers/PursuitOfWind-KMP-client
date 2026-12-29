package io.github.esseckers.pursuitofwind.feature.today.presentation.navigation

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.esseckers.pursuitofwind.core.CollectEffects
import io.github.esseckers.pursuitofwind.core.link.rememberForecastSourceOpener
import io.github.esseckers.pursuitofwind.core.link.rememberMessageSharer
import io.github.esseckers.pursuitofwind.core.link.rememberRouteOpener
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.today.presentation.mapper.sessionMessage
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.TodayEffect
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.TodayIntent
import io.github.esseckers.pursuitofwind.feature.today.presentation.view.TodayScreen
import io.github.esseckers.pursuitofwind.feature.today.presentation.viewmodel.TodayViewModel
import kotlinx.datetime.LocalDate
import org.koin.compose.viewmodel.koinViewModel

/**
 * Connects [TodayScreen] to its [TodayViewModel]. [onOpenSpot] navigates to a spot's forecast, [onOpenProfile] to the
 * profile, [onAddSpot] to the map to add a spot and [onOpenSpots] to the list of them. "Route" opens a maps app and,
 * when none can, says so in a snackbar; "Share" opens the system's share sheet. No layout here.
 */
@Composable
internal fun TodayRoute(
    onOpenSpot: (SpotId, LocalDate) -> Unit,
    onOpenProfile: () -> Unit,
    onAddSpot: () -> Unit,
    onOpenSpots: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TodayViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val openRoute = rememberRouteOpener(snackbarHostState)
    val openForecastSource = rememberForecastSourceOpener(snackbarHostState)
    val share = rememberMessageSharer()
    CollectEffects(viewModel.effects) { effect ->
        when (effect) {
            is TodayEffect.OpenSpot -> onOpenSpot(effect.spotId, effect.date)
            is TodayEffect.OpenRoute -> openRoute(effect.destination)
            is TodayEffect.Share -> share { sessionMessage(effect.day) }
            TodayEffect.OpenForecastSource -> openForecastSource()
            TodayEffect.OpenProfile -> onOpenProfile()
            TodayEffect.AddSpot -> onAddSpot()
            TodayEffect.OpenSpots -> onOpenSpots()
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    TodayScreen(
        state = state,
        onIntent = { intent ->
            // A second tap while the screen is already leaving would wait in the ViewModel and navigate again after back.
            if (intent == TodayIntent.Refresh || lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) viewModel.onIntent(intent)
        },
        snackbarHostState = snackbarHostState,
        modifier = modifier,
    )
}
