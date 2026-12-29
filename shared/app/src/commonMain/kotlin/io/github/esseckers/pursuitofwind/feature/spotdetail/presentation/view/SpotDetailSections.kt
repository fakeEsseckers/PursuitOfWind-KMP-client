package io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import io.github.esseckers.pursuitofwind.core.designsystem.component.IconLine
import io.github.esseckers.pursuitofwind.core.designsystem.component.VerdictBadge
import io.github.esseckers.pursuitofwind.core.designsystem.icon.AppIcons
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Sizes
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Spacing
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.action_route
import io.github.esseckers.pursuitofwind.core.resources.action_route_description
import io.github.esseckers.pursuitofwind.core.resources.action_share
import io.github.esseckers.pursuitofwind.core.resources.action_share_description
import io.github.esseckers.pursuitofwind.core.resources.decimal_separator
import io.github.esseckers.pursuitofwind.core.resources.details_temperature
import io.github.esseckers.pursuitofwind.core.resources.details_wind
import io.github.esseckers.pursuitofwind.core.resources.today_kite
import io.github.esseckers.pursuitofwind.core.ui.formatKiteSize
import io.github.esseckers.pursuitofwind.core.ui.reasonLabel
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.engine.model.Verdict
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
 * What the rider does with the spot at [location] once they have seen its forecast: the way there, and telling a friend.
 * Two big buttons along the bottom; at large font sizes on a narrow phone they stand one above the other.
 */
@Composable
internal fun SpotActions(
    spotName: String,
    location: GeoPoint,
    onRoute: (GeoPoint) -> Unit,
    onShare: (String, GeoPoint) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier =
            modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(Spacing.m)
                .fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.s, Alignment.CenterHorizontally),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
    ) {
        FloatingAction(
            icon = AppIcons.Route,
            text = stringResource(Res.string.action_route),
            description = stringResource(Res.string.action_route_description, spotName),
            onClick = { onRoute(location) },
            modifier = Modifier.testTag("spot.route"),
        )
        FloatingAction(
            icon = AppIcons.Share,
            text = stringResource(Res.string.action_share),
            description = stringResource(Res.string.action_share_description, spotName),
            onClick = { onShare(spotName, location) },
            modifier = Modifier.testTag("spot.share"),
        )
    }
}

@Composable
private fun FloatingAction(
    icon: ImageVector,
    text: String,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ExtendedFloatingActionButton(onClick = onClick, modifier = modifier.semantics { contentDescription = description }) {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalAlignment = Alignment.CenterVertically) {
            Icon(imageVector = icon, contentDescription = null, modifier = Modifier.size(Sizes.icon))
            Text(text = text, style = MaterialTheme.typography.labelLarge)
        }
    }
}
