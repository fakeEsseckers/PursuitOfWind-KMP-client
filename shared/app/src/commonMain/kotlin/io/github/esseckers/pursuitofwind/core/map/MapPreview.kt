package io.github.esseckers.pursuitofwind.core.map

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import io.github.esseckers.pursuitofwind.core.designsystem.component.IconLine
import io.github.esseckers.pursuitofwind.core.designsystem.icon.AppIcons
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Spacing
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.spot_map_offline
import org.jetbrains.compose.resources.stringResource

/**
 * A picture of one place: the base map with its pin, [height] tall. The whole picture is one button that [onOpen]s the
 * map ([openLabel] says so to screen readers, and [description] what the picture is of); the map itself takes no touches.
 * Without a base map (no connection) a quiet placeholder of the same size covers it, and nothing else on the screen
 * changes. Tagged [tag], the placeholder `<tag>.offline`. The map opens where [preview] says and stays there: put another
 * place in a `key` of its own.
 */
@Composable
internal fun MapPreview(
    preview: SpotMapUi,
    map: SpotMap,
    baseMapFailed: Boolean,
    height: Dp,
    description: String,
    openLabel: String,
    tag: String,
    onBaseMap: (loaded: Boolean) -> Unit,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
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
            camera = rememberMapCamera(),
            onTap = {},
            onSpot = {},
            onBaseMap = onBaseMap,
            onCentered = {},
            modifier = Modifier.fillMaxSize(),
        )
        if (baseMapFailed) {
            Box(
                modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceVariant).testTag("$tag.offline"),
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
                    .clickable(onClickLabel = openLabel, role = Role.Button, onClick = onOpen)
                    .semantics(mergeDescendants = true) { contentDescription = description }
                    .testTag(tag),
        )
    }
}
