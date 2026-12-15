package io.github.esseckers.pursuitofwind.core.location

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.github.esseckers.pursuitofwind.core.designsystem.component.ActionButton
import io.github.esseckers.pursuitofwind.core.designsystem.component.StatusBanner
import io.github.esseckers.pursuitofwind.core.designsystem.icon.AppIcons
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.action_close
import io.github.esseckers.pursuitofwind.core.resources.action_open_settings
import io.github.esseckers.pursuitofwind.core.resources.my_location_off
import io.github.esseckers.pursuitofwind.core.resources.my_location_unavailable
import org.jetbrains.compose.resources.stringResource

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
