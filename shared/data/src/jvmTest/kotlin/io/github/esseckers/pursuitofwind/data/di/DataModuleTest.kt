package io.github.esseckers.pursuitofwind.data.di

import androidx.datastore.core.DataStore
import io.github.esseckers.pursuitofwind.contract.PlatformDto
import io.github.esseckers.pursuitofwind.data.Environment
import io.github.esseckers.pursuitofwind.data.fake.ControllableClock
import io.github.esseckers.pursuitofwind.data.fake.THURSDAY_MORNING
import io.github.esseckers.pursuitofwind.data.internal.network.RetryPolicy
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.data.model.Outcome
import io.github.esseckers.pursuitofwind.data.network.fakeServer
import io.github.esseckers.pursuitofwind.data.network.forwardingEngine
import io.github.esseckers.pursuitofwind.data.repository.AccountRepository
import io.github.esseckers.pursuitofwind.data.repository.ForecastRepository
import io.github.esseckers.pursuitofwind.data.repository.ProfileRepository
import io.github.esseckers.pursuitofwind.data.repository.SpotRepository
import io.github.esseckers.pursuitofwind.engine.model.Bearing
import io.ktor.client.HttpClient
import io.ktor.client.engine.HttpClientEngine
import io.ktor.http.encodedPath
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.dsl.koinApplication
import org.koin.dsl.module
import org.koin.test.verify.verify
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.time.Duration.Companion.minutes

class DataModuleTest {
    /**
     * Koin checks the constructor parameters of every definition. The ones listed here are passed by hand in
     * `dataModule` (values, lambdas, the DataStore built by the platform module), not resolved from the graph.
     */
    private val builtByHand =
        listOf(
            DataStore::class,
            HttpClient::class,
            RetryPolicy::class,
            PlatformDto::class,
            Function0::class,
        )

    @OptIn(KoinExperimentalAPI::class)
    @Test
    fun `every definition of the data module can be created`() {
        dataModule(Environment.Fake).verify(extraTypes = builtByHand)
        dataModule(Environment.Remote("https://api.example.invalid")).verify(extraTypes = builtByHand)
    }

    @Test
    fun `the remote environment sends every request to its base URL`() =
        runTest {
            val asked = mutableListOf<String>()
            // On the test's dispatcher, so the client's timeouts do not run out in virtual time while it answers.
            val server = fakeServer(ControllableClock(THURSDAY_MORNING))
            // In place of the engine for a real server: it notes where the app sends, and answers as the server would.
            val wire =
                module {
                    single<HttpClientEngine> {
                        forwardingEngine(server) { request, forward ->
                            asked += "${request.url.protocol.name}://${request.url.host}${request.url.encodedPath}"
                            forward()
                        }
                    }
                }
            val koin = koinApplication { modules(dataModule(Environment.Remote("https://api.example.test")), wire) }.koin
            try {
                val signedIn = koin.get<AccountRepository>().signIn()
                assertIs<Outcome.Success<*>>(signedIn, signedIn.toString())
                val spots = koin.get<SpotRepository>().refresh()
                assertIs<Outcome.Success<*>>(spots, spots.toString())

                assertEquals(
                    listOf("https://api.example.test/v1/auth/anonymous", "https://api.example.test/v1/spots"),
                    asked.distinct(),
                )
            } finally {
                koin.close()
            }
        }

    @Test
    fun `the fake environment works end to end through Koin`() =
        runTest {
            val koin = koinApplication { modules(dataModule(Environment.Fake, ControllableClock(THURSDAY_MORNING))) }.koin
            try {
                listOf(
                    ProfileRepository::class,
                    SpotRepository::class,
                    ForecastRepository::class,
                ).forEach { koin.get<Any>(it) }
                val spots = koin.get<SpotRepository>()

                val user = koin.get<AccountRepository>().signIn()
                val added = spots.add("Salt Lagoon", GeoPoint(53.0712, 8.2156), Bearing(270.0), 60.minutes, TimeZone.of("Europe/Berlin"))

                assertEquals(Outcome.Success("usr_0001"), user)
                assertIs<Outcome.Success<*>>(added)
                assertEquals(
                    listOf("Salt Lagoon"),
                    spots.spots
                        .first()
                        .value
                        .map { it.name },
                )
            } finally {
                koin.close()
            }
        }
}
