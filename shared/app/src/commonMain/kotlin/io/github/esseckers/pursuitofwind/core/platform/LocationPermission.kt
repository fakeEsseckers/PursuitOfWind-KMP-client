package io.github.esseckers.pursuitofwind.core.platform

/**
 * Whether the system lets the app read the rider's position while the app is open, and the ways to change that. Each
 * platform binds its own in its Koin platform module. The position itself is read by the map and never leaves the
 * device.
 */
internal interface LocationPermission {
    /** True when the app may read the position right now. On Android either the precise or the approximate one counts. */
    suspend fun granted(): Boolean

    /**
     * Asks the rider with the system's dialog, where the system still shows one, and says whether the position may be
     * read afterwards. Once the rider has refused for good, the system stops asking: this is then false at once, and
     * [openSettings] is the way to turn it on.
     */
    suspend fun request(): Boolean

    /** Opens the system's settings of this app. */
    fun openSettings()
}
