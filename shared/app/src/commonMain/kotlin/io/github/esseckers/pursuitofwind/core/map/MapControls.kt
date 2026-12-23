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
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.coerceIn
import io.github.esseckers.pursuitofwind.core.designsystem.icon.AppIcons
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Sizes
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Spacing
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.action_my_location
import io.github.esseckers.pursuitofwind.core.resources.action_zoom_in
import io.github.esseckers.pursuitofwind.core.resources.action_zoom_out
import org.jetbrains.compose.resources.stringResource

/**
 * The controls the app draws over a map, one column at the end edge: zoom in and zoom out as one segmented surface, and
 * "My location" under them. The column stands at the middle of the box that holds the map, and a panel or a notice that
 * appears or grows does not move it. Only one that would reach it moves it, and only as far as needed: the column then
 * stands [Sizes.mapOrnamentClearance] clear of the covered part ([covered], what the screen passes to [SpotMap.Show]),
 * so it never sits under a panel, the notices, "Done" or "Create a new spot". Where the free part is too short to hold the
 * column with that clearance at both ends, it is centred in the free part instead ([controlsTop]). The cutouts and
 * system bars at the end are kept clear too. Every control is a 48 dp square on a surface like the map's own controls,
 * and never shrinks, whatever the room. Call it inside the box that holds the map. Tagged `<tagPrefix>.zoomIn`,
 * `<tagPrefix>.zoomOut` and `<tagPrefix>.myLocation`; the zoom buttons press on [zoom], which the map follows.
 *
 * The gap to the end edge is [Spacing.s], the library's own `MapOverlay.Spacing`, so the column keeps the gap the
 * library's zoom buttons had and stands in one line with its compass (top end) and credits (bottom end).
 *
 * The map keeps those two ornaments at the ends of the free part, [Sizes.mapOrnamentClearance] each. The whole column
 * shows only when the free part holds it with that clearance above and below. In less room (a phone on its side under
 * a panel, the keyboard open) the zoom buttons are left out, since a pinch still zooms, and "My location" stays alone,
 * still a 48 dp square, even where the free part is shorter than the button.
 */
@Composable
internal fun BoxScope.MapControls(
    zoom: MapZoom,
    onMyLocation: () -> Unit,
    covered: PaddingValues,
    tagPrefix: String,
    modifier: Modifier = Modifier,
) {
    val direction = LocalLayoutDirection.current
    BoxWithConstraints(
        modifier =
            modifier
                .matchParentSize()
                // Only the sides: the column's place comes from the whole height of the box, not from the free part.
                .padding(start = covered.calculateStartPadding(direction), end = covered.calculateEndPadding(direction))
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.End))
                .padding(end = Spacing.s),
    ) {
        val coveredTop = covered.calculateTopPadding()
        val coveredBottom = covered.calculateBottomPadding()
        val free = maxHeight - coveredTop - coveredBottom
        val withZoom = free >= FULL_HEIGHT + Sizes.mapOrnamentClearance * 2
        val height = if (withZoom) FULL_HEIGHT else Sizes.touchTarget
        val top =
            controlsTop(
                boxHeight = maxHeight,
                coveredTop = coveredTop,
                coveredBottom = coveredBottom,
                height = height,
                clearance = Sizes.mapOrnamentClearance,
            )
        ControlsColumn(
            withZoom = withZoom,
            zoom = zoom,
            onMyLocation = onMyLocation,
            tagPrefix = tagPrefix,
            modifier =
                Modifier
                    .align(Alignment.TopEnd)
                    // Placed by hand: a column taller than a very short box must keep its size, not be squeezed.
                    .layout { measurable, constraints ->
                        val fixed = height.roundToPx()
                        val placeable =
                            measurable.measure(
                                Constraints(maxWidth = constraints.maxWidth, minHeight = fixed, maxHeight = fixed),
                            )
                        layout(placeable.width, constraints.maxHeight) { placeable.place(0, top.roundToPx()) }
                    },
        )
    }
}

@Composable
private fun ControlsColumn(
    withZoom: Boolean,
    zoom: MapZoom,
    onMyLocation: () -> Unit,
    tagPrefix: String,
    modifier: Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(Spacing.s)) {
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

/**
 * The top of a column [height] tall in a box [boxHeight] tall, with [coveredTop] and [coveredBottom] of it covered.
 * The column stands at the middle of the whole box, moved only as far as needed to stand [clearance] clear of the
 * covered parts. Where the free part cannot hold the column with that clearance at both ends, the column stands at the
 * middle of the free part; a free part shorter than the column it sticks out of equally at both ends. The two rules
 * give the same place where the free part is exactly [height] plus twice [clearance]. A box covered whole, or by more
 * than its height (a very short map under a panel), has a free part of no height where the covered parts meet.
 */
internal fun controlsTop(
    boxHeight: Dp,
    coveredTop: Dp,
    coveredBottom: Dp,
    height: Dp,
    clearance: Dp,
): Dp {
    val freeTop = coveredTop.coerceAtMost(boxHeight)
    val freeBottom = (boxHeight - coveredBottom).coerceAtLeast(freeTop)
    val topmost = freeTop + clearance
    val bottommost = freeBottom - clearance - height
    // The same two values decide the branch and bound the place, so the bounds can never be the wrong way round.
    return if (bottommost < topmost) {
        freeTop + (freeBottom - freeTop - height) / 2
    } else {
        ((boxHeight - height) / 2).coerceIn(topmost, bottommost)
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
