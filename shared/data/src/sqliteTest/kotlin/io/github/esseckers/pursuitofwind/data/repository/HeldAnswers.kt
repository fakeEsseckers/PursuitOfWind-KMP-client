package io.github.esseckers.pursuitofwind.data.repository

import io.github.esseckers.pursuitofwind.data.network.forwardingEngine
import io.ktor.client.engine.mock.MockRequestHandleScope
import io.ktor.client.request.HttpRequestData
import io.ktor.client.request.HttpResponseData
import io.ktor.http.HttpMethod
import kotlinx.coroutines.CompletableDeferred

/**
 * Keeps the server's answers to [method] [path] from the device while [holding], until [release], so a test can act
 * while such a request is in flight. With [beforeServer] the request itself waits, and the server answers it only then.
 */
internal class HeldAnswers(
    private val method: HttpMethod,
    private val path: String,
    private val beforeServer: Boolean = false,
) {
    var holding = false

    /** Whether a request is being held, or was. */
    var reached = false
        private set

    /** How many requests of this kind were sent so far. */
    var sent = 0
        private set
    private val gate = CompletableDeferred<Unit>()

    /** For [forwardingEngine]: passes every request on, and holds the ones asked for while [holding]. */
    val intercept: suspend MockRequestHandleScope.(HttpRequestData, suspend () -> HttpResponseData) -> HttpResponseData =
        { request, forward ->
            if (request.method == method && request.url.encodedPath == path) {
                sent++
                if (beforeServer) hold()
                forward().also { if (!beforeServer) hold() }
            } else {
                forward()
            }
        }

    fun release() {
        gate.complete(Unit)
    }

    private suspend fun hold() {
        if (!holding) return
        reached = true
        gate.await()
    }
}
