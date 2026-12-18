package io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.view

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import io.github.esseckers.pursuitofwind.core.designsystem.component.IconLine
import io.github.esseckers.pursuitofwind.core.designsystem.component.VerdictBadge
import io.github.esseckers.pursuitofwind.core.designsystem.icon.AppIcons
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Sizes
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Spacing
import io.github.esseckers.pursuitofwind.core.map.SpotMap
import io.github.esseckers.pursuitofwind.core.map.SpotMapUi
import io.github.esseckers.pursuitofwind.core.map.rememberMapZoom
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.action_route
import io.github.esseckers.pursuitofwind.core.resources.action_route_description
import io.github.esseckers.pursuitofwind.core.resources.decimal_separator
import io.github.esseckers.pursuitofwind.core.resources.details_temperature
import io.github.esseckers.pursuitofwind.core.resources.details_wind
import io.github.esseckers.pursuitofwind.core.resources.spot_add
import io.github.esseckers.pursuitofwind.core.resources.spot_map_offline
import io.github.esseckers.pursuitofwind.core.resources.spot_preview_description
import io.github.esseckers.pursuitofwind.core.resources.spot_preview_open
import io.github.esseckers.pursuitofwind.core.resources.today_kite
import io.github.esseckers.pursuitofwind.core.ui.formatKiteSize
import io.github.esseckers.pursuitofwind.core.ui.reasonLabel
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.engine.model.Verdict
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.AddUi
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.HourDetailsUi
import org.jetbrains.compose.resources.stringResource

/**
 * The selected hour in one line under the chart, which wraps at large font sizes: its time, the verdict, the wind with
 * its gusts and direction, the kite size when there is one, the temperature and, for an hour that is not a GO, the most
 * severe reason. Screen readers announce it when the selection changes.
 */
@Composable
internal fun HourDetailsLine(
    details: HourDetailsUi,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier =
            modifier
                .fillMaxWidth()
                .semantics(
                    mergeDescendants = true,
                ) { liveRegion = LiveRegionMode.Polite }
                .testTag("spot.details"),
        horizontalArrangement = Arrangement.spacedBy(Spacing.m),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = details.time, style = MaterialTheme.typography.titleMedium)
        VerdictBadge(verdict = details.verdict)
        val wind =
            stringResource(
                Res.string.details_wind,
                windText(details.mean, details.unit),
                windText(details.gust, details.unit),
                stringResource(compassWords(details.compass)),
            )
        IconLine(icon = AppIcons.Wind, text = wind)
        if (details.verdict != Verdict.NO_GO) {
            details.kiteM2?.let { size ->
                val kite = formatKiteSize(size, decimalSeparator = stringResource(Res.string.decimal_separator).single())
                IconLine(icon = AppIcons.Kite, text = stringResource(Res.string.today_kite, kite))
            }
        }
        Text(text = stringResource(Res.string.details_temperature, details.tempC), style = MaterialTheme.typography.bodyLarge)
        details.reason?.let {
            Text(
                text = stringResource(reasonLabel(it, details.rentalKites)),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("spot.reason"),
            )
        }
    }
}

/**
 * A picture of the spot: the base map with its pin and the arrow to its water, [height] tall (the chart's). The whole
 * picture is one button that [onOpen]s the map on this spot; the map itself takes no touches. Without a base map (no
 * connection) a quiet placeholder of the same size covers it, and nothing else on the screen changes.
 */
@Composable
internal fun SpotMapPreview(
    name: String,
    preview: SpotMapUi,
    map: SpotMap,
    baseMapFailed: Boolean,
    height: Dp,
    onBaseMap: (loaded: Boolean) -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(Res.string.spot_preview_description, name)
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(height)
                .clip(MaterialTheme.shapes.medium),
    ) {
        map.Show(
            map = preview,
            covered = PaddingValues(),
            zoom = rememberMapZoom(),
            onLongPress = {},
            onTap = {},
            onSpot = {},
            onBaseMap = onBaseMap,
            onCentered = {},
            modifier = Modifier.fillMaxSize(),
        )
        if (baseMapFailed) {
            Box(
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant).testTag("spot.map.offline"),
                contentAlignment = Alignment.Center,
            ) {
                IconLine(
                    icon = AppIcons.Map,
                    text = stringResource(Res.string.spot_map_offline),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = Spacing.m),
                )
            }
        }
        // The click target lies over the map, not under it: a platform map view takes every touch that reaches it. The
        // map below gets none, and its credits stay visible.
        Box(
            modifier =
                Modifier
                    .matchParentSize()
                    .clickable(onClickLabel = stringResource(Res.string.spot_preview_open), role = Role.Button, onClick = onOpen)
                    .semantics(mergeDescendants = true) { contentDescription = description }
                    .testTag("spot.map"),
        )
    }
}

/**
 * The buttons floating at the bottom centre over the content, clear of the navigation bar and the cutouts: "Add to mine"
 * for a spot the rider does not follow ([add]; the reason the last attempt failed is announced right above it, and while the
 * spot is added it says so and takes no taps) and "Route" ([route], where the spot is) under it. They stand one under the
 * other, so each keeps its full label at twice the font size on a narrow phone. The screen measures them, through
 * [modifier], to leave the content's end clear of them.
 */
@Composable
internal fun SpotActions(
    add: AddUi?,
    route: GeoPoint?,
    spotName: String,
    onAdd: () -> Unit,
    onRoute: (GeoPoint) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(Spacing.m)
                .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        add?.let { AddToMine(it, onAdd) }
        route?.let { RouteButton(it, spotName, onRoute, primary = add == null) }
    }
}

@Composable
private fun AddToMine(
    add: AddUi,
    onAdd: () -> Unit,
) {
    add.error?.let {
        Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.errorContainer) {
            Text(
                text = stringResource(it),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
                modifier = Modifier.padding(Spacing.m).semantics { liveRegion = LiveRegionMode.Polite }.testTag("spot.addError"),
            )
        }
    }
    ExtendedFloatingActionButton(
        onClick = { if (!add.busy) onAdd() },
        modifier = Modifier.semantics { if (add.busy) disabled() }.testTag("spot.add"),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalAlignment = Alignment.CenterVertically) {
            if (add.busy) {
                CircularProgressIndicator(
                    modifier = Modifier.size(Sizes.iconSmall),
                    color = LocalContentColor.current,
                    strokeWidth = Sizes.progressStroke,
                )
            }
            Text(text = stringResource(Res.string.spot_add), style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** "Route" to the spot: the main button of the screen when it stands alone, the quieter one under "Add to mine". */
@Composable
private fun RouteButton(
    destination: GeoPoint,
    spotName: String,
    onRoute: (GeoPoint) -> Unit,
    primary: Boolean,
) {
    val description = stringResource(Res.string.action_route_description, spotName)
    ExtendedFloatingActionButton(
        onClick = { onRoute(destination) },
        modifier = Modifier.semantics { contentDescription = description }.testTag("spot.route"),
        containerColor = if (primary) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.secondaryContainer,
        contentColor = if (primary) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalAlignment = Alignment.CenterVertically) {
            Icon(imageVector = AppIcons.Route, contentDescription = null, modifier = Modifier.size(Sizes.icon))
            Text(text = stringResource(Res.string.action_route), style = MaterialTheme.typography.labelLarge)
        }
    }
}
