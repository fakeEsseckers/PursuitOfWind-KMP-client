package io.github.esseckers.pursuitofwind.core.location

import io.github.esseckers.pursuitofwind.core.map.MyPositionUi

/**
 * What a screen with a map knows about "my location", the same on every map. It lives in the screen's inputs and is
 * folded by [MyLocationReducer]; the map gets [position], the screen shows [notice].
 *
 * @property shown the system lets the app read the position, so the map shows where the rider is.
 * @property centering the camera still has to go to the rider, and why: when the map opened, or when the rider tapped
 *   the button (only then does a missing position say so). Cleared when the map reports.
 * @property asking the system's question is on screen or on its way; a tap meanwhile does nothing.
 * @property opened the rule for a map that has just opened has run, so it does not run again when the screen comes back.
 * @property notice what the rider has to be told: the position is off for the app, or not available.
 */
internal data class MyLocationState(
    val shown: Boolean = false,
    val centering: Centering? = null,
    val asking: Boolean = false,
    val opened: Boolean = false,
    val notice: MyLocationNotice? = null,
) {
    /** What the map draws and does for the rider's position. */
    fun position(): MyPositionUi = MyPositionUi(shown = shown, centering = centering != null, byRider = centering == Centering.TAPPED)
}

/** Why the camera goes to the rider. */
internal enum class Centering {
    /** The map opened, and the rider has allowed the position: no word if there is none. */
    OPENED,

    /** The rider tapped "My location": if there is no position, they are told. */
    TAPPED,
}

/** Something the rider has to know about their position. */
internal enum class MyLocationNotice {
    /** The system does not let the app read the position: the way out is the app's settings. */
    PERMISSION_OFF,

    /** The app may read the position but the phone has none (location services off, no fix): nothing moved. */
    NO_POSITION,
}

/** What the rider can do about "my location", on any map. */
internal sealed interface MyLocationIntent {
    /** The "My location" button: ask if the app may, then go to the rider. */
    data object Tap : MyLocationIntent

    /** Open the app's settings, after the system stopped asking. */
    data object OpenSettings : MyLocationIntent

    /** Close the notice. */
    data object DismissNotice : MyLocationIntent

    /** The screen came back to the foreground, perhaps from the system's settings: read the permission again. */
    data object Resumed : MyLocationIntent

    /** The map says the camera went to the rider ([found]), or that there is no position to go to. */
    data class Centered(
        val found: Boolean,
    ) : MyLocationIntent
}

/** What happened about "my location", for [MyLocationReducer]. */
internal sealed interface MyLocationResult {
    /** A question to the system started. */
    data object Asking : MyLocationResult

    /** The question was cut short (the screen went away), with no answer. */
    data object Cancelled : MyLocationResult

    /** The rule for a map that just opened ran: [granted] says whether the position may be read now. */
    data class Opened(
        val granted: Boolean,
    ) : MyLocationResult

    /** The rider tapped the button and the system answered: [granted] says whether the position may be read. */
    data class Answered(
        val granted: Boolean,
    ) : MyLocationResult

    /** The permission was read again, when the screen came back: [granted] says what it is now. */
    data class Rechecked(
        val granted: Boolean,
    ) : MyLocationResult

    /** The map went to the rider ([found]) or had no position to go to. */
    data class Centered(
        val found: Boolean,
    ) : MyLocationResult

    data object NoticeDismissed : MyLocationResult
}
