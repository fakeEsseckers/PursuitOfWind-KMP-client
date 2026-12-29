package io.github.esseckers.pursuitofwind.data.fake

import io.github.esseckers.pursuitofwind.contract.AnonymousSignInRequestDto
import io.github.esseckers.pursuitofwind.contract.ApiRoute
import io.github.esseckers.pursuitofwind.contract.AuthTokensDto
import io.github.esseckers.pursuitofwind.contract.MySpotListDto
import io.github.esseckers.pursuitofwind.contract.MySpotUpdateDto
import io.github.esseckers.pursuitofwind.contract.PlatformDto
import io.github.esseckers.pursuitofwind.contract.ProblemCode
import io.github.esseckers.pursuitofwind.contract.RefreshTokensRequestDto
import io.github.esseckers.pursuitofwind.contract.SpotDto
import io.github.esseckers.pursuitofwind.contract.SpotPageDto
import io.github.esseckers.pursuitofwind.contract.SpotUpdateDto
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
            driver.send(
                ApiRoute.PUT_MY_SPOT,
                "nordstrand-bay",
                token = old.accessToken,
                value = MySpotUpdateDto(driveMinutes = 60, favorite = true),
            )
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
            val followed = driver.call(ApiRoute.LIST_MY_SPOTS, token = fresh.accessToken).decode(MySpotListDto.serializer())
            assertEquals(emptyList(), followed.items)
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
    fun `a spot the rider added stays with its creator and nobody can change it`() =
        runTest {
            val driver = fakeDriver(clock)
            val alex = driver.tokensOf(1)
            val added = driver.send(ApiRoute.CREATE_SPOT, token = alex.accessToken, value = SANDBANK).decode(SpotDto.serializer())
            driver.delete(alex.accessToken)
            val fresh = driver.tokensOf(1).accessToken
            val other = driver.tokensOf(2).accessToken

            val catalog = driver.get(ApiRoute.LIST_SPOT_CATALOG, token = fresh, query = mapOf("limit" to "100"))
            val kept = catalog.decode(SpotPageDto.serializer()).items.single { it.id == added.id }

            assertEquals(alex.userId, kept.createdBy)
            val update = SpotUpdateDto("Renamed", added.location, added.waterBearingDeg)
            listOf(fresh, other).forEach { token ->
                val refused = driver.send(ApiRoute.UPDATE_SPOT, added.id, token = token, value = update)
                assertEquals(403, refused.status)
                assertEquals(ProblemCode.NOT_THE_CREATOR, refused.problem().code)
            }
        }
}
