package id.esseckers.pursuitofwind.feature.spots.presentation.view

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.esseckers.pursuitofwind.core.designsystem.component.LinkRow
import id.esseckers.pursuitofwind.core.designsystem.icon.AppIcons
import id.esseckers.pursuitofwind.core.designsystem.theme.Sizes
import id.esseckers.pursuitofwind.core.designsystem.theme.Spacing
import id.esseckers.pursuitofwind.core.map.SpotMap
import id.esseckers.pursuitofwind.core.resources.Res
import id.esseckers.pursuitofwind.core.resources.action_route_description
import id.esseckers.pursuitofwind.core.resources.action_share_description
import id.esseckers.pursuitofwind.core.resources.my_spots_change
import id.esseckers.pursuitofwind.core.resources.my_spots_delete
import id.esseckers.pursuitofwind.core.resources.my_spots_forecast
import id.esseckers.pursuitofwind.core.resources.my_spots_menu
import id.esseckers.pursuitofwind.core.resources.my_spots_restoring
import id.esseckers.pursuitofwind.core.resources.my_spots_saving
import id.esseckers.pursuitofwind.core.resources.open_spot
import id.esseckers.pursuitofwind.core.resources.spots_drive
import id.esseckers.pursuitofwind.core.resources.spots_drive_longer
import id.esseckers.pursuitofwind.core.resources.spots_drive_shorter
import id.esseckers.pursuitofwind.core.ui.Step
import id.esseckers.pursuitofwind.core.ui.driveText
import id.esseckers.pursuitofwind.core.ui.durationText
import id.esseckers.pursuitofwind.feature.spots.presentation.model.MySpotUi
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsIntent
import org.jetbrains.compose.resources.stringResource

/**
 * One of the rider's spots: a small map with its place, its name, the way there, sharing and a menu, the drive from home
 * and a link to its forecast. Whether Today counts the spot is switched on the map itself. A spot coming back after
 * "Undo" offers nothing yet: there is nothing to open or change until it is added again. Each control is its own node
 * for screen readers, named after the spot.
 */
@Composable
internal fun SpotCard(
    spot: MySpotUi,
    map: SpotMap,
    onIntent: (SpotsIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedCard(modifier = modifier.fillMaxWidth().testTag("myspots.card.${spot.id.value}")) {
        SpotCardMap(spot, map, onIntent)
        Column(modifier = Modifier.padding(start = Spacing.m, end = Spacing.s, top = Spacing.xs, bottom = Spacing.xs)) {
            if (spot.restoring) {
                Restoring(spot)
            } else {
                Header(spot, onIntent)
                Drive(spot, onIntent)
                HorizontalDivider(modifier = Modifier.padding(top = Spacing.s, end = Spacing.s))
                LinkRow(
                    text = stringResource(Res.string.my_spots_forecast),
                    onClickLabel = stringResource(Res.string.open_spot, spot.name),
                    onClick = { onIntent(SpotsIntent.OpenSpot(spot.id)) },
                    modifier = Modifier.testTag("myspots.open.${spot.id.value}"),
                )
            }
        }
    }
}

/** The spot's name with what can be done with it beside it, or under it where a large font needs the whole line. */
@Composable
private fun Header(
    spot: MySpotUi,
    onIntent: (SpotsIntent) -> Unit,
) {
    if (LocalDensity.current.fontScale <= ONE_LINE_MAX_FONT_SCALE) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Name(spot, modifier = Modifier.weight(1f))
            Actions(spot, onIntent)
        }
    } else {
        Name(spot, modifier = Modifier.padding(top = Spacing.s))
        Row { Actions(spot, onIntent) }
    }
}

/** The spot's name, with a small spinner beside it while the spot is saved or added again. */
@Composable
private fun Name(
    spot: MySpotUi,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
        Text(
            text = spot.name,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f, fill = false).semantics { heading() },
        )
        if (spot.saving || spot.restoring) {
            val status = stringResource(if (spot.restoring) Res.string.my_spots_restoring else Res.string.my_spots_saving)
            CircularProgressIndicator(
                strokeWidth = Sizes.progressStroke,
                modifier =
                    Modifier
                        .size(Sizes.iconSmall)
                        .semantics { contentDescription = status }
                        .testTag("myspots.saving.${spot.id.value}"),
            )
        }
    }
}

/** The route and sharing in one tap; changing the spot and deleting it, which are rare, behind the menu. */
@Composable
private fun Actions(
    spot: MySpotUi,
    onIntent: (SpotsIntent) -> Unit,
) {
    SpotAction(
        icon = AppIcons.Map,
        label = stringResource(Res.string.action_route_description, spot.name),
        tag = "myspots.route.${spot.id.value}",
        onClick = { onIntent(SpotsIntent.Route(spot.id)) },
    )
    SpotAction(
        icon = AppIcons.Share,
        label = stringResource(Res.string.action_share_description, spot.name),
        tag = "myspots.share.${spot.id.value}",
        onClick = { onIntent(SpotsIntent.Share(spot.id)) },
    )
    Box {
        var open by remember { mutableStateOf(false) }
        IconButton(onClick = { open = true }, modifier = Modifier.testTag("myspots.menu.${spot.id.value}")) {
            Icon(
                imageVector = AppIcons.More,
                contentDescription = stringResource(Res.string.my_spots_menu, spot.name),
                modifier = Modifier.size(Sizes.icon),
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.my_spots_change)) },
                onClick = {
                    open = false
                    onIntent(SpotsIntent.Change(spot.id))
                },
                modifier = Modifier.testTag("myspots.change.${spot.id.value}"),
            )
            DropdownMenuItem(
                text = { Text(stringResource(Res.string.my_spots_delete)) },
                onClick = {
                    open = false
                    onIntent(SpotsIntent.AskToRemove(spot.id))
                },
                modifier = Modifier.testTag("myspots.remove.${spot.id.value}"),
            )
        }
    }
}

@Composable
private fun SpotAction(
    icon: ImageVector,
    label: String,
    tag: String,
    onClick: () -> Unit,
) {
    OutlinedIconButton(
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        colors = IconButtonDefaults.outlinedIconButtonColors(contentColor = MaterialTheme.colorScheme.primary),
        border = BorderStroke(Sizes.border, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.testTag(tag),
    ) {
        Icon(imageVector = icon, contentDescription = label, modifier = Modifier.size(Sizes.icon))
    }
}

/** The drive from home, changed in steps; the two sides wrap onto lines of their own at a large font. */
@Composable
private fun Drive(
    spot: MySpotUi,
    onIntent: (SpotsIntent) -> Unit,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = Spacing.xs, end = Spacing.s),
        horizontalArrangement = Arrangement.SpaceBetween,
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(Res.string.spots_drive),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
            shape = CircleShape,
            border = BorderStroke(Sizes.border, MaterialTheme.colorScheme.outlineVariant),
            color = Color.Transparent,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                StepButton(AppIcons.Minus, stringResource(Res.string.spots_drive_shorter, spot.name), spot.canShorten) {
                    onIntent(SpotsIntent.ChangeDrive(spot.id, Step.DOWN))
                }
                Text(
                    text = durationText(spot.drive),
                    style = MaterialTheme.typography.titleSmall,
                    textAlign = TextAlign.Center,
                    modifier =
                        Modifier
                            .widthIn(min = VALUE_MIN_WIDTH)
                            .semantics { liveRegion = LiveRegionMode.Polite }
                            .testTag("myspots.drive.${spot.id.value}"),
                )
                StepButton(AppIcons.Plus, stringResource(Res.string.spots_drive_longer, spot.name), spot.canLengthen) {
                    onIntent(SpotsIntent.ChangeDrive(spot.id, Step.UP))
                }
            }
        }
    }
}

@Composable
private fun StepButton(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, enabled = enabled) {
        Icon(imageVector = icon, contentDescription = label, modifier = Modifier.size(Sizes.icon))
    }
}

/** The name and the drive of a spot that is added again. */
@Composable
private fun Restoring(spot: MySpotUi) {
    Name(spot, modifier = Modifier.padding(top = Spacing.s, end = Spacing.s))
    Text(
        text = driveText(spot.drive),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(bottom = Spacing.s),
    )
}

/** Up to this font size the name and its three buttons share a line, and the switch fits beside the pin on the map. */
internal const val ONE_LINE_MAX_FONT_SCALE = 1.3f

/** Room for the usual drives, so the buttons stay where they are as the value changes under the rider's finger. */
private val VALUE_MIN_WIDTH = 72.dp
