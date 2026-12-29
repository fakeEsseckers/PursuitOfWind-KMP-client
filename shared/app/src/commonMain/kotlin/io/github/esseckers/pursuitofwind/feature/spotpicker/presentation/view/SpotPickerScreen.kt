package io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import io.github.esseckers.pursuitofwind.core.designsystem.component.ActionButton
import io.github.esseckers.pursuitofwind.core.designsystem.component.AppSnackbarHost
import io.github.esseckers.pursuitofwind.core.designsystem.component.BarIconButton
import io.github.esseckers.pursuitofwind.core.designsystem.component.MessageState
import io.github.esseckers.pursuitofwind.core.designsystem.component.NavigationBarScrim
import io.github.esseckers.pursuitofwind.core.designsystem.component.RefreshNoticeBanner
import io.github.esseckers.pursuitofwind.core.designsystem.component.ScreenTopBar
import io.github.esseckers.pursuitofwind.core.designsystem.component.Skeleton
import io.github.esseckers.pursuitofwind.core.designsystem.component.contentEndInsets
import io.github.esseckers.pursuitofwind.core.designsystem.component.screenInsets
import io.github.esseckers.pursuitofwind.core.designsystem.icon.AppIcons
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Sizes
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Spacing
import io.github.esseckers.pursuitofwind.core.map.CatalogView
import io.github.esseckers.pursuitofwind.core.map.CatalogViewSwitch
import io.github.esseckers.pursuitofwind.core.map.SpotMap
import io.github.esseckers.pursuitofwind.core.refresh.RefreshNotice
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.action_back
import io.github.esseckers.pursuitofwind.core.resources.action_done
import io.github.esseckers.pursuitofwind.core.resources.action_refresh
import io.github.esseckers.pursuitofwind.core.resources.action_retry
import io.github.esseckers.pursuitofwind.core.resources.banner_spots_failed
import io.github.esseckers.pursuitofwind.core.resources.banner_spots_offline
import io.github.esseckers.pursuitofwind.core.resources.spots_choose
import io.github.esseckers.pursuitofwind.core.resources.spots_empty_body
import io.github.esseckers.pursuitofwind.core.resources.spots_empty_title
import io.github.esseckers.pursuitofwind.core.resources.spots_error_title
import io.github.esseckers.pursuitofwind.core.resources.spots_loading
import io.github.esseckers.pursuitofwind.core.resources.spots_open_map
import io.github.esseckers.pursuitofwind.core.resources.spots_title
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.model.PickSpotUi
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.model.SpotPickerIntent
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.model.SpotPickerState
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.model.SpotPickerState.Content
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The spot catalog to choose favorites from, each with its drive from home, as a list or on [map]; a line under the
 * switch between the two says that these are the spots there already are. Stateless; `SpotPickerRoute` connects it to
 * its ViewModel. "Done" floats at the bottom over the list or the map, so it is in reach however long the list is. It
 * comes once the rider has done something here (chosen a spot, dropped one, set a drive, added a spot on the map) and a
 * spot is chosen; at the end of onboarding a chosen spot is enough ([SpotPickerState.showDone]). "Create a new spot"
 * floats at the bottom end (list, map and empty catalog alike) and opens the map screen where a spot that is not in the
 * catalog yet is added ([onOpenMap]); the two never overlap ([FloatingButtons]). [snackbarHostState] says that
 * coordinates were copied.
 *
 * A rider with no spot has no way on: not even a first launch without a connection, where the picker stays with its
 * retry until the catalog arrives. That is the owner's rule; back still leaves the picker.
 */
@Composable
internal fun SpotPickerScreen(
    state: SpotPickerState,
    map: SpotMap,
    onIntent: (SpotPickerIntent) -> Unit,
    onBack: () -> Unit,
    onOpenMap: () -> Unit,
    modifier: Modifier = Modifier,
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val refresh = { onIntent(SpotPickerIntent.Refresh) }
    Scaffold(
        modifier = modifier,
        topBar = {
            ScreenTopBar(
                title = stringResource(Res.string.spots_title),
                backLabel = stringResource(Res.string.action_back),
                onBack = onBack,
                actions = {
                    BarIconButton(
                        icon = AppIcons.Refresh,
                        label = stringResource(Res.string.action_refresh),
                        onClick = refresh,
                        modifier = Modifier.testTag("spots.refresh"),
                    )
                },
            )
        },
        snackbarHost = { AppSnackbarHost(snackbarHostState) },
        contentWindowInsets = screenInsets(),
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            // What the floating button and the system's navigation bar cover at the bottom: lists and the map's panel
            // leave this much room, and still scroll or draw under it.
            val navigationBar = contentEndInsets().asPaddingValues().calculateBottomPadding()
            var doneHeight by remember { mutableIntStateOf(0) }
            val floating = state.showDone || state.showAddSpot
            // Until the buttons are measured, their minimum room is kept, so the list does not jump when they appear.
            val bottomClear =
                if (floating) maxOf(with(LocalDensity.current) { doneHeight.toDp() }, navigationBar + Sizes.fabClearance) else navigationBar
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
                when (val content = state.content) {
                    Content.Loading -> LoadingSpots()
                    Content.Empty -> NoSpots()
                    is Content.Error -> SpotsError(content.message, refresh)
                    is Content.Ready -> CatalogViews(state, content.spots, map, bottomClear, onIntent)
                }
            }
            NavigationBarScrim(modifier = Modifier.align(Alignment.BottomCenter))
            if (floating) {
                FloatingButtons(
                    modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { doneHeight = it.height },
                    done = if (state.showDone) ({ DoneButton(state, onDone = { onIntent(SpotPickerIntent.Done) }) }) else null,
                    addSpot = if (state.showAddSpot) ({ AddSpotButton(onOpenMap) }) else null,
                )
            }
        }
    }
}

/**
 * The switch between the list and the map, what there is to do in either, and the one chosen. Each switch to the map
 * draws it anew, where all the spots are in sight.
 */
@Composable
private fun CatalogViews(
    state: SpotPickerState,
    spots: List<PickSpotUi>,
    map: SpotMap,
    bottomClear: Dp,
    onIntent: (SpotPickerIntent) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        CatalogViewSwitch(
            view = state.view,
            onChoose = { onIntent(SpotPickerIntent.Show(it)) },
            tagPrefix = "spots",
            modifier = Modifier.padding(start = Spacing.m, end = Spacing.m, top = Spacing.s),
        )
        Text(
            text = stringResource(Res.string.spots_choose),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            // As far from the map or the list under it as from the switch over it.
            modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s).testTag("spots.choose"),
        )
        val shown = state.map
        if (state.view == CatalogView.MAP && shown != null) {
            SpotsOnMap(
                shown,
                state.mapSpot,
                MapNotices(state.notice, state.baseMapFailed, state.locationNotice),
                map,
                bottomClear,
                onIntent,
            )
        } else {
            SpotList(spots, state.notice, bottomClear, onIntent)
        }
    }
}

@Composable
private fun SpotList(
    spots: List<PickSpotUi>,
    notice: RefreshNotice?,
    bottomClear: Dp,
    onIntent: (SpotPickerIntent) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.widthIn(max = Sizes.contentMaxWidth).fillMaxSize().testTag("spots.list"),
        contentPadding = PaddingValues(start = Spacing.m, top = Spacing.s, end = Spacing.m, bottom = Spacing.m + bottomClear),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        notice?.let {
            item(key = "notice") {
                RefreshNoticeBanner(
                    notice = it,
                    offline = Res.string.banner_spots_offline,
                    failed = Res.string.banner_spots_failed,
                    tagPrefix = "spots",
                    onRetry = { onIntent(SpotPickerIntent.Refresh) },
                    modifier = Modifier.padding(bottom = Spacing.s),
                )
            }
        }
        items(spots, key = { it.id.value }) { spot ->
            SpotRow(
                spot = spot,
                onToggle = { onIntent(SpotPickerIntent.Toggle(spot.id)) },
                onDrive = { step -> onIntent(SpotPickerIntent.ChangeDrive(spot.id, step)) },
                onCopy = { onIntent(SpotPickerIntent.CopyCoordinates(spot.id)) },
            )
        }
    }
}

/**
 * The button at the bottom end, which says what it does and is as tall as "Done" while its words fit on one line: a
 * spot that is not in the catalog is added on the map. Where the screen is narrower than its words, they wrap. It is
 * quieter than "Done" (the colours of the map's own buttons), which is what the screen is for.
 */
@Composable
private fun AddSpotButton(onOpenMap: () -> Unit) {
    ExtendedFloatingActionButton(
        onClick = onOpenMap,
        modifier = Modifier.testTag("spots.map"),
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.primary,
    ) {
        Text(
            text = stringResource(Res.string.spots_open_map),
            style = MaterialTheme.typography.labelLarge,
            textAlign = TextAlign.Center,
            // Room above and below wrapped lines; one line is shorter than the button either way.
            modifier = Modifier.padding(vertical = Spacing.s),
        )
    }
}

/**
 * "Done", while it is offered ([SpotPickerState.showDone]); the reason the last save failed is announced right above
 * it. [FloatingButtons] places it at the bottom.
 */
@Composable
private fun DoneButton(
    state: SpotPickerState,
    onDone: () -> Unit,
) {
    Column(
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        state.saveError?.let {
            Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.errorContainer) {
                Text(
                    text = stringResource(it),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.padding(Spacing.m).semantics { liveRegion = LiveRegionMode.Polite }.testTag("spots.saveError"),
                )
            }
        }
        if (state.showDone) {
            ExtendedFloatingActionButton(
                onClick = { if (!state.saving) onDone() },
                // Saving: it says it is not available, as the busy primary button did, and ignores taps.
                modifier = Modifier.semantics { if (state.saving) disabled() }.testTag("spots.done"),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalAlignment = Alignment.CenterVertically) {
                    if (state.saving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(Sizes.iconSmall),
                            color = LocalContentColor.current,
                            strokeWidth = Sizes.progressStroke,
                        )
                    }
                    Text(text = stringResource(Res.string.action_done), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun LoadingSpots() {
    val description = stringResource(Res.string.spots_loading)
    Column(
        modifier =
            Modifier
                .widthIn(max = Sizes.contentMaxWidth)
                .fillMaxWidth()
                .padding(Spacing.m)
                .semantics { contentDescription = description }
                .testTag("spots.loading"),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        repeat(PLACEHOLDER_ROWS) { Skeleton(modifier = Modifier.fillMaxWidth().height(Sizes.rowPlaceholder)) }
    }
}

@Composable
private fun NoSpots() {
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("spots.empty")) {
        MessageState(
            icon = AppIcons.Pin,
            title = stringResource(Res.string.spots_empty_title),
            body = stringResource(Res.string.spots_empty_body),
        )
    }
}

@Composable
private fun SpotsError(
    message: StringResource,
    onRetry: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("spots.error")) {
        MessageState(
            icon = AppIcons.CloudOff,
            title = stringResource(Res.string.spots_error_title),
            body = stringResource(message),
            action = {
                ActionButton(
                    text = stringResource(Res.string.action_retry),
                    onClick = onRetry,
                    modifier = Modifier.testTag("spots.retry"),
                )
            },
        )
    }
}

private const val PLACEHOLDER_ROWS = 4
