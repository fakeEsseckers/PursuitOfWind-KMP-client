package io.github.esseckers.pursuitofwind.feature.spotmap.presentation.view

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.esseckers.pursuitofwind.contract.ApiLimits
import io.github.esseckers.pursuitofwind.core.designsystem.component.ActionButton
import io.github.esseckers.pursuitofwind.core.designsystem.component.DraftTextField
import io.github.esseckers.pursuitofwind.core.designsystem.component.IconLine
import io.github.esseckers.pursuitofwind.core.designsystem.component.PrimaryButton
import io.github.esseckers.pursuitofwind.core.designsystem.component.Stepper
import io.github.esseckers.pursuitofwind.core.designsystem.icon.AppIcons
import io.github.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Spacing
import io.github.esseckers.pursuitofwind.core.link.coordinatesText
import io.github.esseckers.pursuitofwind.core.map.MapCamera
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.action_next
import io.github.esseckers.pursuitofwind.core.resources.action_save
import io.github.esseckers.pursuitofwind.core.resources.name_hint
import io.github.esseckers.pursuitofwind.core.resources.name_question
import io.github.esseckers.pursuitofwind.core.resources.place_here
import io.github.esseckers.pursuitofwind.core.resources.place_hint
import io.github.esseckers.pursuitofwind.core.resources.place_question
import io.github.esseckers.pursuitofwind.core.resources.place_step
import io.github.esseckers.pursuitofwind.core.resources.place_zoom_in
import io.github.esseckers.pursuitofwind.core.resources.spot_map_edit
import io.github.esseckers.pursuitofwind.core.resources.spot_map_legend_danger
import io.github.esseckers.pursuitofwind.core.resources.spot_map_legend_ride
import io.github.esseckers.pursuitofwind.core.resources.spot_map_move
import io.github.esseckers.pursuitofwind.core.resources.spot_map_name
import io.github.esseckers.pursuitofwind.core.resources.spot_map_nearby
import io.github.esseckers.pursuitofwind.core.resources.spot_map_new_here
import io.github.esseckers.pursuitofwind.core.resources.spot_map_save_new
import io.github.esseckers.pursuitofwind.core.resources.spot_map_tap_water
import io.github.esseckers.pursuitofwind.core.resources.spot_map_use_nearby
import io.github.esseckers.pursuitofwind.core.resources.spots_drive
import io.github.esseckers.pursuitofwind.core.resources.spots_drive_longer
import io.github.esseckers.pursuitofwind.core.resources.spots_drive_shorter
import io.github.esseckers.pursuitofwind.core.resources.water_question
import io.github.esseckers.pursuitofwind.core.ui.Step
import io.github.esseckers.pursuitofwind.core.ui.StepperUi
import io.github.esseckers.pursuitofwind.core.ui.durationText
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapIntent
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapPanel
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotStep
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration.Companion.minutes

/**
 * The card under the map: the step the rider is on, or the spot they tapped. [camera] is where the map above it looks,
 * which is the place the rider chooses in the first step.
 */
@Composable
internal fun SpotMapPanelCard(
    panel: SpotMapPanel,
    progress: SpotStep?,
    camera: MapCamera,
    onIntent: (SpotMapIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    ElevatedCard(modifier = modifier.fillMaxWidth().testTag("spotmap.panel")) {
        Column(modifier = Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            progress?.let { StepProgress(it) }
            when (panel) {
                is SpotMapPanel.PlaceOnMap -> PlacePanel(camera, onIntent)

                is SpotMapPanel.Nearby -> NearbyPanel(panel, onIntent)

                is SpotMapPanel.Water -> WaterPanel(panel, onIntent)

                is SpotMapPanel.Details -> DetailsPanel(panel, onIntent)

                is SpotMapPanel.Selected -> SelectedPanel(panel, onIntent)

                // Has a page of its own, without the map.
                is SpotMapPanel.PlaceByText -> Unit
            }
        }
    }
}

/** How far the rider is on the way to a new spot: one bar for each step, those behind and the one they are on filled. */
@Composable
internal fun StepProgress(
    step: SpotStep,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(Res.string.place_step, step.ordinal + 1, SpotStep.entries.size)
    Row(
        modifier = modifier.fillMaxWidth().semantics { contentDescription = description }.testTag("spotmap.progress"),
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        SpotStep.entries.forEach {
            val color = if (it <= step) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
            Box(modifier = Modifier.weight(1f).height(PROGRESS_HEIGHT).background(color, CircleShape))
        }
    }
}

/** What the step asks, announced when it changes. */
@Composable
internal fun StepQuestion(
    text: StringResource,
    modifier: Modifier = Modifier,
) {
    Text(
        text = stringResource(text),
        style = MaterialTheme.typography.titleLarge,
        modifier =
            modifier
                .semantics {
                    heading()
                    liveRegion = LiveRegionMode.Polite
                }.testTag("spotmap.question"),
    )
}

/**
 * The first step on the map. The place under the pin is read from [camera] here and not from the state, since it changes
 * with every frame of a drag. From too far out the pin stands on a whole coast, so there is nothing to choose yet.
 */
@Composable
private fun PlacePanel(
    camera: MapCamera,
    onIntent: (SpotMapIntent) -> Unit,
) {
    val view = camera.view
    val closeEnough = view != null && view.zoom >= MIN_PLACE_ZOOM
    StepQuestion(Res.string.place_question)
    Text(
        text = stringResource(if (closeEnough || view == null) Res.string.place_hint else Res.string.place_zoom_in),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.testTag("spotmap.hint"),
    )
    Text(
        // An empty line until there is a place: the panel, and the map over it, do not move when it comes.
        text = view?.takeIf { closeEnough }?.let { coordinatesText(it.center) }.orEmpty(),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.testTag("spotmap.coordinates"),
    )
    PrimaryButton(
        text = stringResource(Res.string.place_here),
        onClick = { camera.view?.let { onIntent(SpotMapIntent.PlaceHere(it.center)) } },
        enabled = closeEnough,
        modifier = Modifier.testTag("spotmap.here"),
    )
}

@Composable
private fun ColumnScope.NearbyPanel(
    panel: SpotMapPanel.Nearby,
    onIntent: (SpotMapIntent) -> Unit,
) {
    Text(
        text = stringResource(Res.string.spot_map_nearby, panel.name, panel.meters),
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("spotmap.nearby"),
    )
    PrimaryButton(
        text = stringResource(Res.string.spot_map_use_nearby, panel.name),
        onClick = { onIntent(SpotMapIntent.UseNearby) },
        modifier = Modifier.testTag("spotmap.useNearby"),
    )
    ActionButton(
        text = stringResource(Res.string.spot_map_new_here),
        onClick = { onIntent(SpotMapIntent.AddHere) },
        modifier = Modifier.align(Alignment.CenterHorizontally).testTag("spotmap.newHere"),
    )
}

@Composable
private fun WaterPanel(
    panel: SpotMapPanel.Water,
    onIntent: (SpotMapIntent) -> Unit,
) {
    StepQuestion(Res.string.water_question)
    Text(
        text = stringResource(Res.string.spot_map_tap_water),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.testTag("spotmap.hint"),
    )
    panel.water?.let {
        IconLine(
            icon = AppIcons.Wind,
            text = stringResource(waterLabel(it)),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("spotmap.water"),
        )
        ShoreLegend()
    }
    PrimaryButton(
        text = stringResource(Res.string.action_next),
        onClick = { onIntent(SpotMapIntent.Next) },
        enabled = panel.water != null,
        modifier = Modifier.testTag("spotmap.next"),
    )
}

@Composable
private fun ColumnScope.DetailsPanel(
    panel: SpotMapPanel.Details,
    onIntent: (SpotMapIntent) -> Unit,
) {
    if (!panel.editing) StepQuestion(Res.string.name_question)
    DraftTextField(
        value = panel.name,
        version = panel.nameVersion,
        onValueChange = { onIntent(SpotMapIntent.Rename(it)) },
        label = stringResource(Res.string.spot_map_name),
        accepts = { ApiLimits.lengthOf(it) <= ApiLimits.Spot.NAME_MAX_LENGTH },
        modifier = Modifier.testTag("spotmap.name"),
    )
    Text(
        text = stringResource(Res.string.name_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    DriveStepper(panel.drive, name = panel.name, onIntent = onIntent)
    if (panel.editing) {
        ActionButton(
            text = stringResource(Res.string.spot_map_move),
            onClick = { onIntent(SpotMapIntent.MovePlace) },
            enabled = !panel.saving,
            modifier = Modifier.align(Alignment.CenterHorizontally).testTag("spotmap.move"),
        )
    }
    panel.error?.let { SaveError(it) }
    PrimaryButton(
        text = stringResource(if (panel.editing) Res.string.action_save else Res.string.spot_map_save_new),
        onClick = { onIntent(SpotMapIntent.Save) },
        enabled = panel.canSave,
        busy = panel.saving,
        modifier = Modifier.testTag("spotmap.save"),
    )
}

/** What the colours of the ring around the pin mean. */
@Composable
private fun ShoreLegend() {
    val verdicts = PursuitOfWindTheme.colors
    Column(modifier = Modifier.testTag("spotmap.legend"), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        LegendLine(color = verdicts.go.accent, text = stringResource(Res.string.spot_map_legend_ride))
        LegendLine(color = verdicts.noGo.accent, text = stringResource(Res.string.spot_map_legend_danger))
    }
}

@Composable
private fun LegendLine(
    color: Color,
    text: String,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(LEGEND_SWATCH).background(color, CircleShape))
        Text(text = text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun SelectedPanel(
    panel: SpotMapPanel.Selected,
    onIntent: (SpotMapIntent) -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = panel.name,
            style = MaterialTheme.typography.titleMedium,
            modifier =
                Modifier
                    .weight(1f)
                    .semantics {
                        heading()
                        liveRegion = LiveRegionMode.Polite
                    }.testTag("spotmap.selected"),
        )
        ActionButton(
            text = stringResource(Res.string.spot_map_edit),
            onClick = { onIntent(SpotMapIntent.EditSelected) },
            modifier = Modifier.testTag("spotmap.edit"),
        )
    }
}

@Composable
private fun DriveStepper(
    drive: StepperUi,
    name: String,
    onIntent: (SpotMapIntent) -> Unit,
) {
    Stepper(
        label = stringResource(Res.string.spots_drive),
        value = durationText(drive.value.minutes),
        decreaseLabel = stringResource(Res.string.spots_drive_shorter, name),
        increaseLabel = stringResource(Res.string.spots_drive_longer, name),
        onDecrease = { onIntent(SpotMapIntent.ChangeDrive(Step.DOWN)) },
        onIncrease = { onIntent(SpotMapIntent.ChangeDrive(Step.UP)) },
        canDecrease = drive.canDecrease,
        canIncrease = drive.canIncrease,
        modifier = Modifier.fillMaxWidth().testTag("spotmap.drive"),
    )
}

@Composable
private fun SaveError(message: StringResource) {
    Text(
        text = stringResource(message),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.error,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("spotmap.error"),
    )
}

/**
 * From this close a phone shows about 15 km across, and the tip of the pin covers a hundred metres or so: a beach, and
 * not a stretch of coast.
 */
private const val MIN_PLACE_ZOOM = 10.5

private val PROGRESS_HEIGHT = 4.dp

/** The colour dots of the legend, as wide as the ring is on the map. */
private val LEGEND_SWATCH = 14.dp
