package io.github.esseckers.pursuitofwind.feature.spotmap.presentation.view

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Spacing
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.place_step
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotStep
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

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

private val PROGRESS_HEIGHT = 4.dp
