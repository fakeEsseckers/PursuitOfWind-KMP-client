package io.github.esseckers.pursuitofwind.core.location

/**
 * Folds a [MyLocationResult] into [MyLocationState]. Pure, so the three screens with a map share one set of rules and
 * their reducers only hand results over.
 *
 * - A tap that is answered "yes" shows the position and sends the camera there, whatever was pending before.
 * - A tap that is answered "no" is the only way to the "off for this app" notice; the map that opened and found the
 *   permission refused says nothing and stays as it was.
 * - A missing position is told only to a rider who tapped the button.
 * - Coming back to the screen reads the permission again: allowed in the settings shows the dot (the camera stays where
 *   the rider left it) and takes the refusal notice away; taken away in the settings hides it.
 */
internal object MyLocationReducer {
    fun reduce(
        state: MyLocationState,
        result: MyLocationResult,
    ): MyLocationState =
        when (result) {
            MyLocationResult.Asking -> state.copy(asking = true, notice = null)
            MyLocationResult.Cancelled -> state.copy(asking = false)
            is MyLocationResult.Opened -> opened(state, result.granted)
            is MyLocationResult.Answered -> answered(state, result.granted)
            is MyLocationResult.Centered -> centered(state, result.found)
            is MyLocationResult.Rechecked -> rechecked(state, result.granted)
            MyLocationResult.NoticeDismissed -> state.copy(notice = null)
        }

    private fun opened(
        state: MyLocationState,
        granted: Boolean,
    ): MyLocationState {
        val done = state.copy(asking = false, opened = true)
        return when {
            !granted -> done

            // A tap that came while the map was asking has already said where the camera goes and why.
            else -> done.copy(shown = true, centering = state.centering ?: Centering.OPENED)
        }
    }

    private fun answered(
        state: MyLocationState,
        granted: Boolean,
    ): MyLocationState =
        if (granted) {
            state.copy(asking = false, shown = true, centering = Centering.TAPPED, notice = null)
        } else {
            state.copy(asking = false, shown = false, centering = null, notice = MyLocationNotice.PERMISSION_OFF)
        }

    private fun rechecked(
        state: MyLocationState,
        granted: Boolean,
    ): MyLocationState =
        when {
            state.asking -> state
            granted -> state.copy(shown = true, notice = state.notice.takeUnless { it == MyLocationNotice.PERMISSION_OFF })
            else -> state.copy(shown = false, centering = null)
        }

    private fun centered(
        state: MyLocationState,
        found: Boolean,
    ): MyLocationState {
        val reason = state.centering ?: return state
        val notice =
            when {
                found -> null
                reason == Centering.TAPPED -> MyLocationNotice.NO_POSITION
                else -> state.notice
            }
        return state.copy(centering = null, notice = notice)
    }
}
