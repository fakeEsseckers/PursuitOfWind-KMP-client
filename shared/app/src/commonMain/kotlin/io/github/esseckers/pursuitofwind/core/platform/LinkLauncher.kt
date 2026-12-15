package io.github.esseckers.pursuitofwind.core.platform

/** Opens a web link outside the app, in the app that handles it. Each platform binds its own in its Koin platform module. */
internal interface LinkLauncher {
    /**
     * Opens [url] (an `https` link) in the app the system picks, such as Google Maps for a route, or the browser.
     * False when nothing could open it, so the screen can say so.
     */
    fun open(url: String): Boolean
}
