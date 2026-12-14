package io.github.esseckers.pursuitofwind.core.map

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import io.github.esseckers.pursuitofwind.core.designsystem.icon.AppIcons
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Sizes
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Spacing
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.action_my_location
import io.github.esseckers.pursuitofwind.core.resources.action_zoom_in
import io.github.esseckers.pursuitofwind.core.resources.action_zoom_out
import org.jetbrains.compose.resources.stringResource

/**
 * The controls the app draws over a map, one column at the middle of its end edge: zoom in and zoom out as one
 * segmented surface, and "My location" under them. They lie in the part of the map the screen does not cover
 * ([covered], what the screen passes to [SpotMap.Show]), centred in it, so they never sit under a panel, the notices,
 * "Done" or "Add a spot"; the cutouts and system bars at the end are kept clear too. Every control is a 48 dp square on
 * a surface like the map's own controls, and never shrinks, whatever the room. Call it inside the box that holds the
 * map. Tagged `<tagPrefix>.zoomIn`, `<tagPrefix>.zoomOut` and `<tagPrefix>.myLocation`; the zoom buttons press on
 * [zoom], which the map follows.
 *
 * The gap to the end edge is [Spacing.s], the library's own `MapOverlay.Spacing`, so the column stands where the
 * library's zoom buttons stood, in one line with its compass (top end) and credits (bottom end).
 *
 * The map keeps those two ornaments at the ends of the free part, [Sizes.mapOrnamentClearance] each. The whole column
 * shows only when the free part holds it with that clearance above and below. In less room (a phone on its side under
 * a panel, the keyboard open) the zoom buttons are left out, since a pinch still zooms, and "My location" stays alone,
 * still a 48 dp square, centred in the free part even where that is shorter than the button.
 */
@Composable
internal fun BoxScope.MapControls(
    zoom: MapZoom,
    onMyLocation: () -> Unit,
    covered: PaddingValues,
    tagPrefix: String,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(
        modifier =
            modifier
                .matchParentSize()
                .padding(covered)
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End))
                .padding(end = Spacing.s),
        contentAlignment = Alignment.CenterEnd,
    ) {
        val withZoom = maxHeight >= FULL_HEIGHT + Sizes.mapOrnamentClearance * 2
        Column(
            modifier = Modifier.requiredHeight(if (withZoom) FULL_HEIGHT else Sizes.touchTarget),
            verticalArrangement = Arrangement.spacedBy(Spacing.s),
        ) {
            if (withZoom) {
                ControlSurface {
                    ControlButton(
                        AppIcons.Plus,
                        stringResource(Res.string.action_zoom_in),
                        zoom::zoomIn,
                        Modifier.testTag("$tagPrefix.zoomIn"),
                    )
                    Box(
                        modifier =
                            Modifier
                                .requiredSize(width = Sizes.touchTarget, height = Sizes.border)
                                .background(MaterialTheme.colorScheme.outlineVariant),
                    )
                    ControlButton(
                        AppIcons.Minus,
                        stringResource(Res.string.action_zoom_out),
                        zoom::zoomOut,
                        Modifier.testTag("$tagPrefix.zoomOut"),
                    )
                }
            }
            ControlSurface {
                ControlButton(
                    AppIcons.MyLocation,
                    stringResource(Res.string.action_my_location),
                    onMyLocation,
                    Modifier.testTag("$tagPrefix.myLocation"),
                )
            }
        }
    }
}

/** Two 48 dp buttons and the divider, a gap and "My location": the height of the whole column. */
private val FULL_HEIGHT = Sizes.touchTarget * 3 + Sizes.border + Spacing.s

/** A control on the map: a surface with a light shadow, not a call to action. */
@Composable
private fun ControlSurface(content: @Composable () -> Unit) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shadowElevation = Sizes.mapControlElevation,
    ) {
        Column { content() }
    }
}

@Composable
private fun ControlButton(
    icon: ImageVector,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier.requiredSize(Sizes.touchTarget).clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = description, modifier = Modifier.size(Sizes.icon))
    }
}
