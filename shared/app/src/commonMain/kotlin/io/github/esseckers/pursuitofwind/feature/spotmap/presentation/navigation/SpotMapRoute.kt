package io.github.esseckers.pursuitofwind.feature.spotmap.presentation.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import io.github.esseckers.pursuitofwind.core.CollectEffects
import io.github.esseckers.pursuitofwind.core.location.MyLocationIntent
import io.github.esseckers.pursuitofwind.core.map.SpotMap
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapEffect
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapIntent
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.view.SpotMapScreen
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.viewmodel.SpotMapViewModel
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * Connects [SpotMapScreen] to its [SpotMapViewModel] and to the platform's [map]. Opened on [editing], it changes that
 * spot; opened on [showing], it shows that spot, chosen. [settingUp] when it is the last step of
 * setting up. [onAdded] runs once a new spot is saved, [onFinished] once there is nothing left to do here otherwise: a
 * spot was changed, or the rider has it already. Back, the system's or the bar's, goes one step back while there is one,
 * and leaves the map ([onBack]) from the first. No layout here.
 */
@Composable
internal fun SpotMapRoute(
    editing: SpotId?,
    showing: SpotId?,
    settingUp: Boolean,
    onAdded: () -> Unit,
    onFinished: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    map: SpotMap = koinInject(),
    viewModel: SpotMapViewModel = koinViewModel { parametersOf(editing, showing, settingUp) },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LifecycleResumeEffect(viewModel) {
        // Back from the system's settings, the permission may have changed: read it again.
        viewModel.onIntent(SpotMapIntent.Location(MyLocationIntent.Resumed))
        onPauseOrDispose {}
    }
    CollectEffects(viewModel.effects) { effect ->
        when (effect) {
            SpotMapEffect.Added -> onAdded()
            SpotMapEffect.Finished -> onFinished()
        }
    }
    val stepBack = { viewModel.onIntent(SpotMapIntent.Back) }
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = state.canGoBack,
        onBackCompleted = stepBack,
    )
    SpotMapScreen(
        state = state,
        map = map,
        onIntent = viewModel::onIntent,
        onBack = if (state.canGoBack) stepBack else onBack,
        modifier = modifier,
    )
}
