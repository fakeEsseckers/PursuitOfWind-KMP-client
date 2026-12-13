package io.github.esseckers.pursuitofwind.core.location

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.github.esseckers.pursuitofwind.core.designsystem.component.ActionButton
import io.github.esseckers.pursuitofwind.core.designsystem.component.StatusBanner
import io.github.esseckers.pursuitofwind.core.designsystem.icon.AppIcons
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Sizes
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Spacing
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.action_close
import io.github.esseckers.pursuitofwind.core.resources.action_my_location
import io.github.esseckers.pursuitofwind.core.resources.action_open_settings
import io.github.esseckers.pursuitofwind.core.resources.my_location_off
import io.github.esseckers.pursuitofwind.core.resources.my_location_unavailable
import org.jetbrains.compose.resources.stringResource

/**
 * The "My location" button of a map, at the top end of the map under the map's own controls (its compass), clear of
 * everything the screens put at the bottom: the notices, the panel, "Done" and "Add a spot". Call it inside the box that
 * holds the map. Tagged `<tagPrefix>.myLocation`.
 */
@Composable
internal fun BoxScope.MyLocationButton(
    onClick: () -> Unit,
    tagPrefix: String,
    modifier: Modifier = Modifier,
) {
    SmallFloatingActionButton(
        onClick = onClick,
        modifier =
            modifier
                .align(Alignment.TopEnd)
                .padding(top = Spacing.m + Sizes.mapCompassClearance, end = Spacing.m)
                .minimumInteractiveComponentSize()
                .testTag("$tagPrefix.myLocation"),
        // A control on the map, like the map's own: a surface, not a call to action.
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Icon(
            imageVector = AppIcons.MyLocation,
            contentDescription = stringResource(Res.string.action_my_location),
            modifier = Modifier.size(Sizes.icon),
        )
    }
}

/**
 * What the rider has to know about their position, over the bottom of the map with the screen's other notices: that
 * the app may not read it, with the way to the app's settings, or that the phone has none, with a way to close the
 * notice. Tagged `<tagPrefix>.myLocation.notice`, its button `<tagPrefix>.myLocation.settings` or `.dismiss`.
 */
@Composable
internal fun MyLocationNoticeBanner(
    notice: MyLocationNotice,
    onIntent: (MyLocationIntent) -> Unit,
    tagPrefix: String,
    modifier: Modifier = Modifier,
) {
    val off = notice == MyLocationNotice.PERMISSION_OFF
    StatusBanner(
        icon = AppIcons.MyLocation,
        text = stringResource(if (off) Res.string.my_location_off else Res.string.my_location_unavailable),
        modifier = modifier.testTag("$tagPrefix.myLocation.notice"),
        actionBelow = true,
        action = {
            ActionButton(
                text = stringResource(if (off) Res.string.action_open_settings else Res.string.action_close),
                onClick = { onIntent(if (off) MyLocationIntent.OpenSettings else MyLocationIntent.DismissNotice) },
                modifier = Modifier.testTag("$tagPrefix.myLocation.${if (off) "settings" else "dismiss"}"),
            )
        },
    )
}
