package io.github.esseckers.pursuitofwind.data.network

import io.github.esseckers.pursuitofwind.contract.CreateSpotRequestDto
import io.github.esseckers.pursuitofwind.contract.PlatformDto
import io.github.esseckers.pursuitofwind.contract.SpotDto
import io.github.esseckers.pursuitofwind.data.auth.InMemorySecureTokenStore
import io.github.esseckers.pursuitofwind.data.auth.InstallationIdSource
import io.github.esseckers.pursuitofwind.data.auth.RandomInstallationIdSource
import io.github.esseckers.pursuitofwind.data.fake.ControllableClock
import io.github.esseckers.pursuitofwind.data.fake.FakePursuitOfWindServer
import io.github.esseckers.pursuitofwind.data.fake.SANDBANK
import io.github.esseckers.pursuitofwind.data.fake.Seed
import io.github.esseckers.pursuitofwind.data.fake.THURSDAY_MORNING
import io.github.esseckers.pursuitofwind.data.internal.network.AuthSession
import io.github.esseckers.pursuitofwind.data.internal.network.HttpClients
import io.github.esseckers.pursuitofwind.data.internal.network.PursuitOfWindApi
import io.github.esseckers.pursuitofwind.data.internal.network.RetryPolicy
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.plugins.HttpSend
import io.ktor.client.plugins.plugin
import io.ktor.http.content.TextContent
import io.ktor.http.encodedPath
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope

/** A fake server on the test scheduler, so its delays and the client's retry back-off run in virtual time. */
internal fun TestScope.fakeServer(
    clock: ControllableClock = ControllableClock(THURSDAY_MORNING),
    seed: Seed = Seed.default(),
): FakePursuitOfWindServer = FakePursuitOfWindServer(clock, seed, StandardTestDispatcher(testScheduler))

/** The request to add a spot called [name]; everything else about it is the same each time. */
internal fun newSpot(name: String): CreateSpotRequestDto = SANDBANK.copy(name = name)

/**
 * The network half of the data layer as the app wires it: one device (its own token store) talking to [engine].
 * [authPaths] and [authBodies] record every call of the auth client, [apiSends] every attempt of the API client including retries.
 */
internal class NetworkHarness(
    engine: HttpClientEngine,
    baseUrl: String = FakePursuitOfWindServer.BASE_URL,
    installationIds: InstallationIdSource = RandomInstallationIdSource,
    onSignedIn: suspend (userId: String, newUser: Boolean) -> Unit = { _, _ -> },
) {
    val tokens = InMemorySecureTokenStore()
    val authPaths = mutableListOf<String>()
    val authBodies = mutableListOf<String>()
    val apiSends = mutableListOf<String>()
    val clients: HttpClients = HttpClients(engine, baseUrl, RetryPolicy.Deterministic) { session }
    val session = AuthSession({ clients.auth }, tokens, PlatformDto.ANDROID, installationIds, onSignedIn)
    val api = PursuitOfWindApi(clients.api)

    init {
        clients.auth.plugin(HttpSend).intercept { request ->
            authPaths += request.url.encodedPath
            authBodies += (request.body as? TextContent)?.text.orEmpty()
            execute(request)
        }
        clients.api.plugin(HttpSend).intercept { request ->
            apiSends += "${request.method.value} ${request.url.encodedPath}"
            execute(request)
        }
    }

    /** Every spot the server knows. */
    suspend fun catalog(): List<SpotDto> = api.spotCatalogPage(cursor = null, limit = 100).items
}
