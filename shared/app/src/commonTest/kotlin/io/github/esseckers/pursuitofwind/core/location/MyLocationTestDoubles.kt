package io.github.esseckers.pursuitofwind.core.location

import io.github.esseckers.pursuitofwind.core.platform.LocationPermission
import kotlinx.coroutines.CompletableDeferred

/**
 * The system's say on the position: [allowed] now, and [answer] to the next question, which then stands. With [dialog]
 * set, a question waits until the test completes it, like a dialog on screen.
 */
internal class ScriptedPermission(
    var allowed: Boolean = false,
    var answer: Boolean = false,
) : LocationPermission {
    var requests = 0
    var settingsOpened = 0
    var dialog: CompletableDeferred<Boolean>? = null

    override suspend fun granted(): Boolean = allowed

    override suspend fun request(): Boolean {
        requests++
        allowed = dialog?.await() ?: answer
        return allowed
    }

    override fun openSettings() {
        settingsOpened++
    }
}

/** The device's memory of having asked, in memory. */
internal class MemoryAsks(
    var asked: Boolean = false,
) : LocationAskRepository {
    override suspend fun claim(): Boolean {
        val first = !asked
        asked = true
        return first
    }
}
