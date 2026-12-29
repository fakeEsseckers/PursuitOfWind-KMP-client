package io.github.esseckers.pursuitofwind.feature.spots.presentation.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.esseckers.pursuitofwind.core.designsystem.component.ActionButton
import io.github.esseckers.pursuitofwind.core.designsystem.component.LinkRow
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Spacing
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.action_change
import io.github.esseckers.pursuitofwind.core.resources.action_remove
import io.github.esseckers.pursuitofwind.core.resources.action_share
import io.github.esseckers.pursuitofwind.core.resources.action_share_description
import io.github.esseckers.pursuitofwind.core.resources.my_spots_change
import io.github.esseckers.pursuitofwind.core.resources.my_spots_forecast
import io.github.esseckers.pursuitofwind.core.resources.my_spots_remove
import io.github.esseckers.pursuitofwind.core.resources.my_spots_restoring
import io.github.esseckers.pursuitofwind.core.resources.open_spot
import io.github.esseckers.pursuitofwind.core.ui.driveText
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.MySpotUi
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsIntent
import org.jetbrains.compose.resources.stringResource

/**
 * One of the rider's spots: its name as a heading, the drive from home, a link to its forecast, and what can be done with
 * it. A spot coming back after "Undo" offers nothing yet: there is nothing to open or change until it is added again.
 * Each control is its own node for screen readers, named after the spot.
 */
@Composable
internal fun SpotCard(
    spot: MySpotUi,
    onIntent: (SpotsIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedCard(modifier = modifier.fillMaxWidth().testTag("myspots.card.${spot.id.value}")) {
        Column(modifier = Modifier.padding(start = Spacing.m, end = Spacing.s, top = Spacing.m, bottom = Spacing.xs)) {
            Header(spot)
            Text(
                text = driveText(spot.drive),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("myspots.drive.${spot.id.value}"),
            )
            if (spot.restoring) {
                Spacer(modifier = Modifier.height(Spacing.s))
            } else {
                LinkRow(
                    text = stringResource(Res.string.my_spots_forecast),
                    onClickLabel = stringResource(Res.string.open_spot, spot.name),
                    onClick = { onIntent(SpotsIntent.OpenSpot(spot.id)) },
                    modifier = Modifier.testTag("myspots.open.${spot.id.value}"),
                )
                Actions(spot, onIntent)
            }
        }
    }
}

/** Share, change and remove; they wrap onto a second line at large font sizes. */
@Composable
private fun Actions(
    spot: MySpotUi,
    onIntent: (SpotsIntent) -> Unit,
) {
    // The text of a text button starts inside its padding; pulled back by it, it lines up with the text above.
    FlowRow(modifier = Modifier.offset(x = -TEXT_BUTTON_PADDING)) {
        SpotAction(
            text = stringResource(Res.string.action_share),
            description = stringResource(Res.string.action_share_description, spot.name),
            tag = "myspots.share.${spot.id.value}",
            onClick = { onIntent(SpotsIntent.Share(spot.id)) },
        )
        SpotAction(
            text = stringResource(Res.string.action_change),
            description = stringResource(Res.string.my_spots_change, spot.name),
            tag = "myspots.change.${spot.id.value}",
            onClick = { onIntent(SpotsIntent.Change(spot.id)) },
        )
        SpotAction(
            text = stringResource(Res.string.action_remove),
            description = stringResource(Res.string.my_spots_remove, spot.name),
            tag = "myspots.remove.${spot.id.value}",
            onClick = { onIntent(SpotsIntent.Remove(spot.id)) },
        )
    }
}

@Composable
private fun SpotAction(
    text: String,
    description: String,
    tag: String,
    onClick: () -> Unit,
) {
    ActionButton(
        text = text,
        onClick = onClick,
        modifier = Modifier.semantics { contentDescription = description }.testTag(tag),
    )
}

/** The spot's name, and a small spinner beside it while the spot comes back after "Undo". */
@Composable
private fun Header(spot: MySpotUi) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Text(
            text = spot.name,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (spot.restoring) {
            val status = stringResource(Res.string.my_spots_restoring)
            CircularProgressIndicator(
                strokeWidth = SPINNER_STROKE,
                modifier =
                    Modifier
                        .padding(end = Spacing.s)
                        .size(SPINNER_SIZE)
                        .semantics { contentDescription = status }
                        .testTag("myspots.restoring.${spot.id.value}"),
            )
        }
    }
}

/** As small as the name's line, so the spinner fits beside it without making the card taller. */
private val SPINNER_SIZE = 16.dp
private val SPINNER_STROKE = 2.dp

/** The horizontal padding inside a Material text button. */
private val TEXT_BUTTON_PADDING = 12.dp
