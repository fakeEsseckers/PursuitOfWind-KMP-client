package io.github.esseckers.pursuitofwind.app.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * Opens the link that waits, if any, once the rider is set up: during onboarding it keeps waiting, and Today becoming
 * the root is what lets it through. A spot's forecast is opened here. An invitation only gets the Crew tab here; the
 * tab takes the code, so the link waits until the tab is on screen. While the crew is switched off an invitation is
 * dropped.
 */
@Composable
internal fun OpenLinks(
    links: PendingLinks,
    navigator: Navigator,
    riderIsSetUp: Boolean,
) {
    val link by links.link.collectAsStateWithLifecycle()
    // The link that waits is saved with the screen: a new rider may leave the app during onboarding, and the system
    // may end the process meanwhile. Restored, it waits again, unless a newer link came in with the restart.
    var saved by rememberSaveable { mutableStateOf<String?>(null) }
    remember { saved?.takeIf { links.link.value == null }?.let(links::open) }
    SideEffect { saved = links.link.value?.uri }
    LaunchedEffect(link, riderIsSetUp) {
        val waiting = link
        if (waiting != null && riderIsSetUp) {
            if (navigator.open(waiting)) links.opened(waiting)
        }
    }
}
