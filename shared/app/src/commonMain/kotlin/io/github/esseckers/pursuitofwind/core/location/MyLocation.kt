package io.github.esseckers.pursuitofwind.core.location

import io.github.esseckers.pursuitofwind.core.platform.LocationPermission

/**
 * The rules for asking the rider's permission to show their position on a map, over the platform's [LocationPermission]
 * and the device's memory of having asked ([LocationAskRepository]). Plain Kotlin, shared by every screen with a map.
 * The position itself is read by the map and never leaves the device: nothing here sees it, sends it or stores it.
 */
internal class MyLocation(
    private val permission: LocationPermission,
    private val asks: LocationAskRepository,
) {
    /**
     * A map opened that was not opened for a particular spot. Allowed already: nothing to ask. Never asked: ask now,
     * once, ever. Refused (the question was asked before): say no and leave the map as it would be.
     */
    suspend fun onOpen(): MyLocationResult.Opened {
        // Allowed already, or never asked (the claim is true once, ever) and the rider allows it now.
        val granted = permission.granted() || (asks.claim() && permission.request())
        return MyLocationResult.Opened(granted)
    }

    /**
     * The rider tapped "My location". Allowed already: yes. Otherwise the system is asked, where it still shows its
     * dialog; where it does not, the answer is no at once. Either way the rider has been asked, so a map opening later
     * does not ask again.
     */
    suspend fun onTap(): MyLocationResult.Answered {
        if (permission.granted()) return MyLocationResult.Answered(granted = true)
        asks.claim()
        return MyLocationResult.Answered(granted = permission.request())
    }

    /** Whether the position may be read now, as the system says. */
    suspend fun granted(): Boolean = permission.granted()

    /** Opens the system's settings of the app, where the rider turns the position on after refusing for good. */
    fun openSettings() = permission.openSettings()
}
