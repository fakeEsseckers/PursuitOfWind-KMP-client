package io.github.esseckers.pursuitofwind.data.network

import io.github.esseckers.pursuitofwind.contract.AuthTokensDto
import io.github.esseckers.pursuitofwind.contract.ContractJson
import io.github.esseckers.pursuitofwind.data.fake.ControllableClock
import io.github.esseckers.pursuitofwind.data.fake.THURSDAY_MORNING
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class AuthSessionTest {
    @Test
    fun `the first call signs in and later calls reuse the session`() =
        runTest {
            val signedIn = mutableListOf<String>()
            val device = NetworkHarness(fakeServer().engine, onSignedIn = { userId, _ -> signedIn += userId })

            device.api.myCrews()
            device.api.mySpots()

            assertEquals(listOf("/v1/auth/anonymous"), device.authPaths)
            assertEquals(listOf("usr_0001"), signedIn)
            assertEquals("usr_0001", device.session.userId.value)
        }

    @Test
    fun `an expired access token is refreshed once and the call goes through`() =
        runTest {
            val clock = ControllableClock(THURSDAY_MORNING)
            val device = NetworkHarness(fakeServer(clock).engine)
            device.api.myCrews()

            clock.advanceBy(1.hours + 1.minutes)
            device.api.myCrews()

            assertEquals(listOf("/v1/auth/anonymous", "/v1/auth/refresh"), device.authPaths)
        }

    @Test
    fun `parallel calls with an expired token share one refresh`() =
        runTest {
            val clock = ControllableClock(THURSDAY_MORNING)
            val device = NetworkHarness(fakeServer(clock).engine)
            device.api.myCrews()

            clock.advanceBy(2.hours)
            (1..5).map { async { device.api.myCrews() } }.awaitAll()

            assertEquals(1, device.authPaths.count { it == "/v1/auth/refresh" })
        }

    @Test
    fun `a refused refresh signs in again as the same user`() =
        runTest {
            val signedIn = mutableListOf<String>()
            val device = NetworkHarness(fakeServer().engine, onSignedIn = { userId, _ -> signedIn += userId })
            device.api.myCrews()
            // As after the server forgot the session: neither token is known any more.
            val lost = AuthTokensDto("usr_0001", "at_lost", "rt_lost", THURSDAY_MORNING + 1.hours)
            device.tokens.write("session", ContractJson.encodeToString(AuthTokensDto.serializer(), lost))
            device.clients.forgetTokens()

            device.api.myCrews()

            assertEquals(listOf("/v1/auth/anonymous", "/v1/auth/refresh", "/v1/auth/anonymous"), device.authPaths)
            assertEquals(listOf("usr_0001", "usr_0001"), signedIn)
        }

    @Test
    fun `clearing the session keeps the installation and so the user`() =
        runTest {
            val device = NetworkHarness(fakeServer().engine)
            device.api.myCrews()

            device.session.clear()
            device.clients.forgetTokens()
            device.api.myCrews()

            assertEquals(listOf("/v1/auth/anonymous", "/v1/auth/anonymous"), device.authPaths)
            assertEquals("usr_0001", device.session.userId.value)
        }

    @Test
    fun `forgetting the user drops the tokens and the installation id and the next sign-in is a new user`() =
        runTest {
            val device = NetworkHarness(fakeServer().engine)
            val first = device.session.tokens()

            device.session.forget()
            device.clients.forgetTokens()

            assertEquals(null, device.session.userId.value)
            assertEquals(null, device.tokens.read("session"))
            assertEquals(null, device.tokens.read("installation_id"))
            val second = device.session.tokens()
            assertNotEquals(first.userId, second.userId)
            assertEquals(2, device.authBodies.distinct().size)
        }

    @Test
    fun `a refresh for a token that was already replaced returns the new tokens without asking again`() =
        runTest {
            val device = NetworkHarness(fakeServer().engine)
            val old = device.session.tokens()

            val first = device.session.refresh(staleAccessToken = old.accessToken)
            val second = device.session.refresh(staleAccessToken = old.accessToken)

            assertEquals(first, second)
            assertEquals(listOf("/v1/auth/anonymous", "/v1/auth/refresh"), device.authPaths)
        }

    @Test
    fun `without a stored id the source's id is sent and stored`() =
        runTest {
            val device = NetworkHarness(fakeServer().engine, installationIds = { FROM_SOURCE })

            device.session.tokens()

            assertEquals(1, device.authBodies.size)
            assertTrue(FROM_SOURCE in device.authBodies.single())
            assertEquals(FROM_SOURCE, device.tokens.read("installation_id"))
        }

    @Test
    fun `a stored id wins over the source and is not replaced`() =
        runTest {
            var asked = 0
            val device = NetworkHarness(fakeServer().engine, installationIds = { FROM_SOURCE.also { asked++ } })
            device.tokens.write("installation_id", STORED)

            device.session.tokens()

            assertTrue(STORED in device.authBodies.single())
            assertEquals(STORED, device.tokens.read("installation_id"))
            assertEquals(0, asked)
        }

    @Test
    fun `later sign-ins send the same id and the source is asked once`() =
        runTest {
            var asked = 0
            val device = NetworkHarness(fakeServer().engine, installationIds = { FROM_SOURCE.also { asked++ } })
            device.session.tokens()

            device.session.clear()
            device.clients.forgetTokens()
            device.session.tokens()

            assertEquals(2, device.authBodies.size)
            assertTrue(device.authBodies.all { FROM_SOURCE in it })
            assertEquals(1, asked)
            assertEquals(FROM_SOURCE, device.tokens.read("installation_id"))
        }

    private companion object {
        const val FROM_SOURCE = "6f0e2a3c-1b4d-8e5f-9a6b-7c8d9e0f1a2b"
        const val STORED = "0b6c7a52-3f1e-4c8d-9a7b-5e2f1d0c4b3a"
    }
}
