package io.github.esseckers.pursuitofwind.feature.spotmap.presentation.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.esseckers.pursuitofwind.core.designsystem.component.ActionButton
import io.github.esseckers.pursuitofwind.core.designsystem.component.DraftTextField
import io.github.esseckers.pursuitofwind.core.designsystem.component.IconLine
import io.github.esseckers.pursuitofwind.core.designsystem.component.PrimaryButton
import io.github.esseckers.pursuitofwind.core.designsystem.component.SectionTitle
import io.github.esseckers.pursuitofwind.core.designsystem.component.contentEndInsets
import io.github.esseckers.pursuitofwind.core.designsystem.icon.AppIcons
import io.github.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Sizes
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Spacing
import io.github.esseckers.pursuitofwind.core.link.coordinatesText
import io.github.esseckers.pursuitofwind.core.map.MapCameraUi
import io.github.esseckers.pursuitofwind.core.map.MapPreview
import io.github.esseckers.pursuitofwind.core.map.SpotMap
import io.github.esseckers.pursuitofwind.core.map.SpotMapUi
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.action_next
import io.github.esseckers.pursuitofwind.core.resources.action_paste
import io.github.esseckers.pursuitofwind.core.resources.place_adjust
import io.github.esseckers.pursuitofwind.core.resources.place_easier_on_map
import io.github.esseckers.pursuitofwind.core.resources.place_field
import io.github.esseckers.pursuitofwind.core.resources.place_formats
import io.github.esseckers.pursuitofwind.core.resources.place_found
import io.github.esseckers.pursuitofwind.core.resources.place_help_copy
import io.github.esseckers.pursuitofwind.core.resources.place_help_open
import io.github.esseckers.pursuitofwind.core.resources.place_help_paste
import io.github.esseckers.pursuitofwind.core.resources.place_help_press
import io.github.esseckers.pursuitofwind.core.resources.place_help_title
import io.github.esseckers.pursuitofwind.core.resources.place_link_without_place
import io.github.esseckers.pursuitofwind.core.resources.place_not_found
import io.github.esseckers.pursuitofwind.core.resources.place_nothing_to_paste
import io.github.esseckers.pursuitofwind.core.resources.place_question
import io.github.esseckers.pursuitofwind.core.resources.spot_preview_description
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.PlaceProblem
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.PlaceSource
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapIntent
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapPanel
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotStep
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Duration.Companion.milliseconds

/**
 * The first step for a rider who has the place as text: numbers from a map, a link, or a message from a friend with
 * either. What is found shows on a small map ([map]), to check that it is the beach and not a car park in town; a link that
 * says nothing about its place gets the way to the numbers instead. "Next" stands under the page, within reach of the
 * thumb, and the page scrolls.
 */
@Composable
internal fun ColumnScope.PlaceByTextPane(
    panel: SpotMapPanel.PlaceByText,
    progress: SpotStep?,
    map: SpotMap,
    baseMapFailed: Boolean,
    onIntent: (SpotMapIntent) -> Unit,
) {
    Column(
        modifier =
            Modifier
                .weight(1f)
                .widthIn(max = Sizes.contentMaxWidth)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.m, vertical = Spacing.s)
                .testTag("spotmap.byText"),
        verticalArrangement = Arrangement.spacedBy(Spacing.m),
    ) {
        progress?.let { StepProgress(it) }
        StepQuestion(Res.string.place_question)
        PlaceField(panel, onIntent)
        val found = panel.found
        if (found != null) FoundPlace(found, map, baseMapFailed, onIntent)
        if (panel.problem == PlaceProblem.LINK_WITHOUT_PLACE) {
            CoordinatesHelp()
        } else {
            Text(
                text = stringResource(Res.string.place_formats),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("spotmap.formats"),
            )
        }
        if (panel.problem == PlaceProblem.LINK_WITHOUT_PLACE || panel.problem == PlaceProblem.NO_PLACE) {
            ActionButton(
                text = stringResource(Res.string.place_easier_on_map),
                onClick = { onIntent(SpotMapIntent.ChooseSource(PlaceSource.MAP)) },
                modifier = Modifier.align(Alignment.CenterHorizontally).testTag("spotmap.onMap"),
            )
        }
    }
    PrimaryButton(
        text = stringResource(Res.string.action_next),
        onClick = { onIntent(SpotMapIntent.Next) },
        enabled = panel.found != null,
        modifier =
            Modifier
                .widthIn(max = Sizes.contentMaxWidth)
                .windowInsetsPadding(contentEndInsets())
                .padding(Spacing.m)
                .testTag("spotmap.next"),
    )
}

/** The field with "Paste" beside it, or under it when the font is large: the text is what needs the room. */
@Composable
private fun PlaceField(
    panel: SpotMapPanel.PlaceByText,
    onIntent: (SpotMapIntent) -> Unit,
) {
    val problem =
        when (panel.problem) {
            PlaceProblem.LINK_WITHOUT_PLACE -> Res.string.place_link_without_place
            PlaceProblem.NO_PLACE -> Res.string.place_not_found
            PlaceProblem.NOTHING_TO_PASTE -> Res.string.place_nothing_to_paste
            null -> null
        }
    val field: @Composable (Modifier) -> Unit = { modifier ->
        DraftTextField(
            value = panel.text,
            version = panel.version,
            onValueChange = { onIntent(SpotMapIntent.TypePlace(it)) },
            label = stringResource(Res.string.place_field),
            error = problem?.let { stringResource(it) },
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
            modifier = modifier.testTag("spotmap.place"),
        )
    }
    val paste: @Composable (Modifier) -> Unit = { modifier ->
        FilledTonalButton(
            onClick = { onIntent(SpotMapIntent.PastePlace) },
            modifier = modifier.heightIn(min = Sizes.touchTarget).testTag("spotmap.paste"),
        ) {
            Text(text = stringResource(Res.string.action_paste), style = MaterialTheme.typography.labelLarge)
        }
    }
    if (LocalDensity.current.fontScale > SIDE_BY_SIDE_MAX_FONT_SCALE) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            field(Modifier)
            paste(Modifier.fillMaxWidth())
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.s)) {
            field(Modifier.weight(1f))
            // Beside the field's box, which starts under its label and is a little taller than the button.
            paste(Modifier.padding(top = Spacing.s + Spacing.xs))
        }
    }
}

/** The place in the rider's text, on a map of its own that opens the big one to move the pin. */
@Composable
private fun ColumnScope.FoundPlace(
    found: GeoPoint,
    map: SpotMap,
    baseMapFailed: Boolean,
    onIntent: (SpotMapIntent) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        IconLine(
            icon = AppIcons.Check,
            text = stringResource(Res.string.place_found),
            style = MaterialTheme.typography.titleSmall,
            iconTint = PursuitOfWindTheme.colors.go.accent,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("spotmap.found"),
        )
        Text(
            text = coordinatesText(found),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("spotmap.coordinates"),
        )
    }
    val adjust = stringResource(Res.string.place_adjust)
    // A map stays where it opened: another place is another map. Not one for each digit, though: it waits for a pause.
    var previewed by remember { mutableStateOf(found) }
    LaunchedEffect(found) {
        delay(TYPING_PAUSE)
        previewed = found
    }
    key(previewed) {
        MapPreview(
            preview = SpotMapUi(pin = previewed, start = MapCameraUi(previewed, MapCameraUi.SPOT_ZOOM), preview = true),
            map = map,
            baseMapFailed = baseMapFailed,
            height = PREVIEW_HEIGHT,
            description = stringResource(Res.string.spot_preview_description, coordinatesText(found)),
            openLabel = adjust,
            tag = "spotmap.preview",
            onBaseMap = { onIntent(SpotMapIntent.BaseMap(loaded = it)) },
            onOpen = { onIntent(SpotMapIntent.AdjustOnMap) },
        )
    }
    ActionButton(
        text = adjust,
        onClick = { onIntent(SpotMapIntent.AdjustOnMap) },
        modifier = Modifier.align(Alignment.CenterHorizontally).testTag("spotmap.adjust"),
    )
}

/** How to get from a link the app cannot read to the numbers it can. */
@Composable
private fun CoordinatesHelp() {
    val steps =
        listOf(
            Res.string.place_help_open,
            Res.string.place_help_press,
            Res.string.place_help_copy,
            Res.string.place_help_paste,
        )
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("spotmap.help"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
    ) {
        Column(modifier = Modifier.padding(Spacing.m), verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
            SectionTitle(stringResource(Res.string.place_help_title))
            steps.forEachIndexed { index, step ->
                // One line to a screen reader: the number belongs to its step.
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.s),
                    modifier = Modifier.semantics(mergeDescendants = true) {},
                ) {
                    Text(text = "${index + 1}.", style = MaterialTheme.typography.bodyMedium)
                    Text(text = stringResource(step), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/** From this font size on, "Paste" beside the field would leave no room to see the text in it. */
internal const val SIDE_BY_SIDE_MAX_FONT_SCALE = 1.3f

private val PREVIEW_HEIGHT = 196.dp

/** Longer than between two digits, shorter than a wait. */
private val TYPING_PAUSE = 400.milliseconds
