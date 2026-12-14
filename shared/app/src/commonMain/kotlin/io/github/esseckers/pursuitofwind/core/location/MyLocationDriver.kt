package io.github.esseckers.pursuitofwind.core.location

import io.github.esseckers.pursuitofwind.core.launchFinishing
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * The work a screen's ViewModel does for "my location", so that the three screens with a map do it the same way. The
 * ViewModel makes one over its own scope, reads [current] from its state and hands every result to [dispatch] (which
 * wraps it in the screen's own result type).
 */
internal class MyLocationDriver(
    private val location: MyLocation,
    private val scope: CoroutineScope,
    private val current: () -> MyLocationState,
    private val dispatch: (MyLocationResult) -> Unit,
) {
    fun handle(intent: MyLocationIntent) {
        when (intent) {
            MyLocationIntent.Tap -> {
                tapped()
            }

            MyLocationIntent.OpenSettings -> {
                location.openSettings()
                dispatch(MyLocationResult.NoticeDismissed)
            }

            MyLocationIntent.DismissNotice -> {
                dispatch(MyLocationResult.NoticeDismissed)
            }

            MyLocationIntent.Resumed -> {
                if (!current().asking) scope.launch { dispatch(MyLocationResult.Rechecked(location.granted())) }
            }

            is MyLocationIntent.Centered -> {
                dispatch(MyLocationResult.Centered(intent.found))
            }
        }
    }

    /**
     * A map opened that was not opened for a particular spot: allowed, ask once, or leave the map alone
     * ([MyLocation.onOpen]). Runs once for the screen, however often it is shown again.
     */
    fun opened() {
        val state = current()
        if (state.opened || state.asking) return
        ask { location.onOpen() }
    }

    private fun tapped() {
        if (current().asking) return
        ask { location.onTap() }
    }

    private fun ask(work: suspend () -> MyLocationResult) {
        dispatch(MyLocationResult.Asking)
        scope.launchFinishing(unfinished = MyLocationResult.Cancelled, work = work, onFinish = dispatch)
    }
}
