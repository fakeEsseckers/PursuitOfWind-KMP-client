package io.github.esseckers.pursuitofwind.data.fake

import io.github.esseckers.pursuitofwind.contract.AnonymousSignInRequestDto
import io.github.esseckers.pursuitofwind.contract.ApiRoute
import io.github.esseckers.pursuitofwind.contract.AuthTokensDto
import io.github.esseckers.pursuitofwind.contract.PlatformDto
import io.github.esseckers.pursuitofwind.contract.RefreshTokensRequestDto
import io.github.esseckers.pursuitofwind.contract.SpotDto
import io.github.esseckers.pursuitofwind.contract.SpotListDto
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class AccountDeletionTest {
    private val clock = ControllableClock(THURSDAY_MORNING)

    private suspend fun FakeApiDriver.tokensOf(installation: Int): AuthTokensDto =
        send(
            ApiRoute.SIGN_IN_ANONYMOUSLY,
            token = null,
            value = AnonymousSignInRequestDto(FakeApiDriver.installationId(installation), PlatformDto.ANDROID),
        ).decode(AuthTokensDto.serializer())

    private suspend fun FakeApiDriver.delete(token: String) =
        call(ApiRoute.DELETE_ACCOUNT, token = token, idempotencyKey = FakeApiDriver.key(1))

    @Test
    fun `the account is deleted and its sessions stop working`() =
        runTest {
            val driver = fakeDriver(clock)
            val alex = driver.tokensOf(1)

            val deleted = driver.delete(alex.accessToken)

            assertEquals(204, deleted.status)
            assertEquals("", deleted.body)
            assertNull(deleted.headers["Idempotent-Replayed"])
            assertEquals(401, driver.call(ApiRoute.GET_PROFILE, token = alex.accessToken).status)
            val refresh = driver.send(ApiRoute.REFRESH_TOKENS, token = null, value = RefreshTokensRequestDto(alex.refreshToken))
            assertEquals(401, refresh.status)
        }

    @Test
    fun `a repeat is refused with the same key or another`() =
        runTest {
            val driver = fakeDriver(clock)
            val alex = driver.tokensOf(1).accessToken
            driver.delete(alex)

            assertEquals(401, driver.delete(alex).status)
            assertEquals(401, driver.call(ApiRoute.DELETE_ACCOUNT, token = alex, idempotencyKey = FakeApiDriver.key(2)).status)
        }

    @Test
    fun `a key that is not a UUID is refused and nothing is deleted`() =
        runTest {
            val driver = fakeDriver(clock)
            val alex = driver.tokensOf(1).accessToken

            assertEquals(422, driver.call(ApiRoute.DELETE_ACCOUNT, token = alex, idempotencyKey = "nope").status)

            assertEquals(404, driver.call(ApiRoute.GET_PROFILE, token = alex).status)
        }

    @Test
    fun `signing in again with the installation id is a new empty user`() =
        runTest {
            val driver = fakeDriver(clock)
            val old = driver.tokensOf(1)
            driver.send(ApiRoute.PUT_PROFILE, token = old.accessToken, value = ALEX_PROFILE)
            driver.send(ApiRoute.CREATE_SPOT, token = old.accessToken, value = SANDBANK)
            driver.delete(old.accessToken)

            val again =
                driver.send(
                    ApiRoute.SIGN_IN_ANONYMOUSLY,
                    token = null,
                    value = AnonymousSignInRequestDto(FakeApiDriver.installationId(1), PlatformDto.ANDROID),
                )
            val fresh = again.decode(AuthTokensDto.serializer())

            assertEquals(201, again.status)
            assertNotEquals(old.userId, fresh.userId)
            assertEquals(404, driver.call(ApiRoute.GET_PROFILE, token = fresh.accessToken).status)
            val spots = driver.call(ApiRoute.LIST_SPOTS, token = fresh.accessToken).decode(SpotListDto.serializer())
            assertEquals(emptyList(), spots.items)
        }

    @Test
    fun `the keys of a deleted user replay for nobody`() =
        runTest {
            val driver = fakeDriver(clock)
            val old = driver.tokensOf(1)
            driver.send(ApiRoute.CREATE_SPOT, token = old.accessToken, value = SANDBANK, idempotencyKey = FakeApiDriver.key(5))
            driver.delete(old.accessToken)
            val fresh = driver.tokensOf(1).accessToken

            val again = driver.send(ApiRoute.CREATE_SPOT, token = fresh, value = SANDBANK, idempotencyKey = FakeApiDriver.key(5))

            assertEquals(201, again.status)
            assertNull(again.headers["Idempotent-Replayed"])
        }

    @Test
    fun `the spots of a deleted rider are gone and those of others stay`() =
        runTest {
            val driver = fakeDriver(clock)
            val alex = driver.tokensOf(1)
            val jonas = driver.tokensOf(2).accessToken
            val deleted = driver.send(ApiRoute.CREATE_SPOT, token = alex.accessToken, value = SANDBANK).decode(SpotDto.serializer())
            val kept = driver.send(ApiRoute.CREATE_SPOT, token = jonas, value = SANDBANK).decode(SpotDto.serializer())

            driver.delete(alex.accessToken)

            val fresh = driver.tokensOf(1).accessToken
            assertEquals(404, driver.call(ApiRoute.GET_SPOT_FORECAST, deleted.id, token = fresh).status)
            assertEquals(200, driver.call(ApiRoute.GET_SPOT_FORECAST, kept.id, token = jonas).status)
        }
}
