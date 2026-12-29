package io.github.esseckers.pursuitofwind.data.fake

import io.github.esseckers.pursuitofwind.contract.AnonymousSignInRequestDto
import io.github.esseckers.pursuitofwind.contract.ApiHeaders
import io.github.esseckers.pursuitofwind.contract.ApiRoute
import io.github.esseckers.pursuitofwind.contract.AuthTokensDto
import io.github.esseckers.pursuitofwind.contract.CreateSpotRequestDto
import io.github.esseckers.pursuitofwind.contract.MySpotUpdateDto
import io.github.esseckers.pursuitofwind.contract.PlatformDto
import io.github.esseckers.pursuitofwind.contract.ProblemCode
import io.github.esseckers.pursuitofwind.contract.SpotPageDto
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

class IdempotencyTest {
    private val seeded = Seed.default().spots.size

    private suspend fun FakeApiDriver.createSpot(
        token: String,
        key: String?,
        request: CreateSpotRequestDto = SANDBANK,
    ): FakeExchange = send(ApiRoute.CREATE_SPOT, token = token, value = request, idempotencyKey = key)

    /** How many spots riders have added, whoever they are. */
    private suspend fun FakeApiDriver.spotCount(token: String): Int =
        call(ApiRoute.LIST_SPOT_CATALOG, token = token).decode(SpotPageDto.serializer()).items.size - seeded

    @Test
    fun `a retried request gets the stored response and changes nothing twice`() =
        runTest {
            val driver = fakeDriver()
            val token = driver.signIn()

            val first = driver.createSpot(token, FakeApiDriver.key(1))
            val retry = driver.createSpot(token, FakeApiDriver.key(1))

            assertEquals(first.status, retry.status)
            assertEquals(first.body, retry.body)
            assertNull(first.headers[ApiHeaders.IDEMPOTENT_REPLAYED])
            assertEquals("true", retry.headers[ApiHeaders.IDEMPOTENT_REPLAYED])
            assertEquals(1, driver.spotCount(token))
        }

    @Test
    fun `the same key with a different body is rejected`() =
        runTest {
            val driver = fakeDriver()
            val token = driver.signIn()
            driver.createSpot(token, FakeApiDriver.key(3))

            val reused = driver.createSpot(token, FakeApiDriver.key(3), SANDBANK.copy(name = "Other"))

            assertEquals(422, reused.status)
            assertEquals(ProblemCode.IDEMPOTENCY_KEY_REUSED, reused.problem().code)
            assertEquals(1, driver.spotCount(token))
        }

    @Test
    fun `a key is scoped to user and method and path`() =
        runTest {
            val driver = fakeDriver()
            val alex = driver.signIn(1)
            val mira = driver.signIn(2)
            val key = FakeApiDriver.key(4)
            val follow = MySpotUpdateDto(driveMinutes = 60, favorite = true)
            driver.createSpot(alex, key)

            val otherUser = driver.createSpot(mira, key)
            val otherPath = driver.send(ApiRoute.PUT_MY_SPOT, "salt-lagoon", token = alex, value = follow, idempotencyKey = key)
            val otherMethod = driver.call(ApiRoute.DELETE_MY_SPOT, "salt-lagoon", token = alex, idempotencyKey = key)

            val answers = listOf(otherUser, otherPath, otherMethod)
            assertEquals(listOf(201, 200, 204), answers.map { it.status })
            assertEquals(emptyList(), answers.mapNotNull { it.headers[ApiHeaders.IDEMPOTENT_REPLAYED] })
            assertEquals(2, driver.spotCount(alex))
        }

    @Test
    fun `a key is kept for 24 hours`() =
        runTest {
            val clock = ControllableClock(THURSDAY_MORNING)
            val driver = fakeDriver(clock)
            val key = FakeApiDriver.key(5)
            driver.createSpot(driver.signIn(), key)

            clock.advanceBy(23.hours + 59.minutes)
            val withinADay = driver.createSpot(driver.signIn(), key)
            clock.advanceBy(1.minutes)
            val afterADay = driver.createSpot(driver.signIn(), key)

            assertEquals("true", withinADay.headers[ApiHeaders.IDEMPOTENT_REPLAYED])
            assertNull(afterADay.headers[ApiHeaders.IDEMPOTENT_REPLAYED])
            assertEquals(2, driver.spotCount(driver.signIn()))
        }

    @Test
    fun `keys must be UUIDs`() =
        runTest {
            val driver = fakeDriver()
            val token = driver.signIn()

            val response = driver.createSpot(token, "again")

            assertEquals(ProblemCode.VALIDATION_FAILED, response.problem().code)
            assertEquals(0, driver.spotCount(token))
        }

    @Test
    fun `the token endpoints ignore Idempotency-Key`() =
        runTest {
            val driver = fakeDriver()
            val request = AnonymousSignInRequestDto(FakeApiDriver.installationId(1), PlatformDto.ANDROID)

            val first = driver.send(ApiRoute.SIGN_IN_ANONYMOUSLY, token = null, value = request, idempotencyKey = "not-a-uuid")
            val second = driver.send(ApiRoute.SIGN_IN_ANONYMOUSLY, token = null, value = request, idempotencyKey = "not-a-uuid")

            assertEquals(201, first.status)
            assertEquals(200, second.status)
            assertNotEquals(first.decode(AuthTokensDto.serializer()).accessToken, second.decode(AuthTokensDto.serializer()).accessToken)
        }
}
