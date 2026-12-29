package io.github.esseckers.pursuitofwind.core.link

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.esseckers.pursuitofwind.core.platform.ShareLauncher
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.share_place
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString
import org.koin.compose.koinInject

/**
 * What a rider sends about a spot: its [name], the coordinates of [location] and a link that shows it on a map. A friend
 * with this app pastes the message as it is to add the spot ([readPlace]); one without it opens the link. The rider's own
 * place and profile are not in it.
 */
internal suspend fun placeMessage(
    name: String,
    location: GeoPoint,
): String = "$name\n${placeLines(location)}"

/** Where a spot is, as the end of a message: the coordinates on one line, the link on the next. */
internal suspend fun placeLines(location: GeoPoint): String =
    "${getString(Res.string.share_place, coordinatesText(location))}\n${placeLink(location)}"

/**
 * What "Share" does on a screen: offers the message [text] writes to the apps that take text, through [launcher]. One
 * sheet at a time: a second tap while the first message is written, or while its sheet covers the screen, does nothing.
 */
@Composable
internal fun rememberMessageSharer(launcher: ShareLauncher = koinInject()): (text: suspend () -> String) -> Unit {
    val scope = rememberCoroutineScope()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    return remember(launcher, lifecycle) {
        var sharing: Job? = null
        { text ->
            if (sharing?.isActive != true && lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                sharing = scope.launch { launcher.share(text()) }
            }
        }
    }
}
