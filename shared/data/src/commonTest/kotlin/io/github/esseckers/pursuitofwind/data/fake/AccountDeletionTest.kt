package io.github.esseckers.pursuitofwind.data.fake

import io.github.esseckers.pursuitofwind.contract.AnonymousSignInRequestDto
import io.github.esseckers.pursuitofwind.contract.ApiRoute
import io.github.esseckers.pursuitofwind.contract.AuthTokensDto
import io.github.esseckers.pursuitofwind.contract.CreateCrewRequestDto
import io.github.esseckers.pursuitofwind.contract.CrewDto
import io.github.esseckers.pursuitofwind.contract.CrewEventDto
import io.github.esseckers.pursuitofwind.contract.CrewFeedDto
import io.github.esseckers.pursuitofwind.contract.CrewListDto
import io.github.esseckers.pursuitofwind.contract.CrewMemberListDto
import io.github.esseckers.pursuitofwind.contract.JoinCrewRequestDto
import io.github.esseckers.pursuitofwind.contract.MemberLeftEventDto
import io.github.esseckers.pursuitofwind.contract.MemberRoleDto
import io.github.esseckers.pursuitofwind.contract.MySpotListDto
import io.github.esseckers.pursuitofwind.contract.MySpotUpdateDto
import io.github.esseckers.pursuitofwind.contract.PlatformDto
import io.github.esseckers.pursuitofwind.contract.ProblemCode
import io.github.esseckers.pursuitofwind.contract.RefreshTokensRequestDto
import io.github.esseckers.pursuitofwind.contract.RideCancelledEventDto
import io.github.esseckers.pursuitofwind.contract.RideDto
import io.github.esseckers.pursuitofwind.contract.RideStatusDto
import io.github.esseckers.pursuitofwind.contract.SeatReleasedEventDto
import io.github.esseckers.pursuitofwind.contract.SpotDto
import io.github.esseckers.pursuitofwind.contract.SpotPageDto
import io.github.esseckers.pursuitofwind.contract.SpotUpdateDto
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.minutes

class AccountDeletionTest {
    private val clock = ControllableClock(THURSDAY_MORNING)

    private fun TestScope.quietDriver(): FakeApiDriver = fakeDriver(clock, Seed.default(clock.now()).copy(memberActivity = null))

    private suspend fun FakeApiDriver.tokensOf(installation: Int): AuthTokensDto =
        send(
            ApiRoute.SIGN_IN_ANONYMOUSLY,
            token = null,
            value = AnonymousSignInRequestDto(FakeApiDriver.installationId(installation), PlatformDto.ANDROID),
        ).decode(AuthTokensDto.serializer())

    private suspend fun FakeApiDriver.events(
        crewId: String,
        token: String,
    ): List<CrewEventDto> =
        get(ApiRoute.GET_CREW_FEED, crewId, token = token, query = mapOf("limit" to "100")).decode(CrewFeedDto.serializer()).items

    private suspend fun FakeApiDriver.delete(token: String) =
        call(ApiRoute.DELETE_ACCOUNT, token = token, idempotencyKey = FakeApiDriver.key(1))

    @Test
    fun `the account is deleted and its sessions stop working`() =
        runTest {
            val driver = quietDriver()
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
            val driver = quietDriver()
            val alex = driver.tokensOf(1).accessToken
            driver.delete(alex)

            assertEquals(401, driver.delete(alex).status)
            assertEquals(401, driver.call(ApiRoute.DELETE_ACCOUNT, token = alex, idempotencyKey = FakeApiDriver.key(2)).status)
        }

    @Test
    fun `a key that is not a UUID is refused and nothing is deleted`() =
        runTest {
            val driver = quietDriver()
            val alex = driver.tokensOf(1).accessToken

            assertEquals(422, driver.call(ApiRoute.DELETE_ACCOUNT, token = alex, idempotencyKey = "nope").status)

            assertEquals(404, driver.call(ApiRoute.GET_PROFILE, token = alex).status)
        }

    @Test
    fun `signing in again with the installation id is a new empty user`() =
        runTest {
            val driver = quietDriver()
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
            val driver = quietDriver()
            val old = driver.tokensOf(1)
            val crew = CreateCrewRequestDto("Kept Crew")
            driver.send(ApiRoute.CREATE_CREW, token = old.accessToken, value = crew, idempotencyKey = FakeApiDriver.key(5))
            driver.delete(old.accessToken)
            val fresh = driver.tokensOf(1).accessToken

            val again = driver.send(ApiRoute.CREATE_CREW, token = fresh, value = crew, idempotencyKey = FakeApiDriver.key(5))

            assertEquals(201, again.status)
            assertNull(again.headers["Idempotent-Replayed"])
        }

    @Test
    fun `a spot the rider added stays with its creator and nobody can change it`() =
        runTest {
            val driver = quietDriver()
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

    @Test
    fun `the crew sees the cancelled ride then the released seat then the leaving`() =
        runTest {
            val driver = quietDriver()
            val alex = driver.tokensOf(1)
            val jonas = driver.tokensOf(2)
            val crew =
                driver
                    .send(
                        ApiRoute.CREATE_CREW,
                        token = alex.accessToken,
                        value = CreateCrewRequestDto("Lagoon Kiters"),
                    ).decode(CrewDto.serializer())
            driver.send(ApiRoute.JOIN_CREW, token = jonas.accessToken, value = JoinCrewRequestDto(crew.inviteCode))
            val alexRide =
                driver
                    .send(
                        ApiRoute.CREATE_RIDE,
                        crew.id,
                        token = alex.accessToken,
                        value = rideRequest(seats = 2),
                    ).decode(RideDto.serializer())
            val jonasRide =
                driver
                    .send(
                        ApiRoute.CREATE_RIDE,
                        crew.id,
                        token = jonas.accessToken,
                        value = rideRequest(seats = 2),
                    ).decode(RideDto.serializer())
            driver.call(ApiRoute.TAKE_SEAT, jonasRide.id, token = alex.accessToken)
            val before = driver.events(crew.id, jonas.accessToken).size

            driver.delete(alex.accessToken)

            val after = driver.events(crew.id, jonas.accessToken).drop(before)
            assertEquals(
                listOf("RideCancelled", "SeatReleased", "MemberLeft"),
                after.map { it::class.simpleName!!.removeSuffix("EventDto") },
            )
            assertEquals(alexRide.id, assertIs<RideCancelledEventDto>(after[0]).rideId)
            val released = assertIs<SeatReleasedEventDto>(after[1])
            assertEquals(jonasRide.id, released.rideId)
            assertEquals(2, released.seatsFree)
            val left = assertIs<MemberLeftEventDto>(after[2])
            assertEquals(alex.userId, left.actor.userId)
            assertEquals(after.map { it.id }.sorted(), after.map { it.id })

            assertEquals(
                RideStatusDto.CANCELLED,
                driver.call(ApiRoute.GET_RIDE, alexRide.id, token = jonas.accessToken).decode(RideDto.serializer()).status,
            )
            val seats = driver.call(ApiRoute.GET_RIDE, jonasRide.id, token = jonas.accessToken).decode(RideDto.serializer())
            assertEquals(emptyList(), seats.passengers)
            assertEquals(2, seats.seatsFree)
        }

    @Test
    fun `the earliest member takes over a crew its owner leaves`() =
        runTest {
            val driver = quietDriver()
            val alex = driver.tokensOf(1)
            val jonas = driver.tokensOf(2)
            val mira = driver.tokensOf(3)
            val crew =
                driver
                    .send(
                        ApiRoute.CREATE_CREW,
                        token = alex.accessToken,
                        value = CreateCrewRequestDto("Lagoon Kiters"),
                    ).decode(CrewDto.serializer())
            driver.send(ApiRoute.JOIN_CREW, token = jonas.accessToken, value = JoinCrewRequestDto(crew.inviteCode))
            clock.advanceBy(30.minutes)
            driver.send(ApiRoute.JOIN_CREW, token = mira.accessToken, value = JoinCrewRequestDto(crew.inviteCode))

            driver.delete(alex.accessToken)

            val left = driver.events(crew.id, jonas.accessToken).last()
            assertEquals(jonas.userId, assertIs<MemberLeftEventDto>(left).newOwnerId)
            val members =
                driver
                    .call(
                        ApiRoute.LIST_CREW_MEMBERS,
                        crew.id,
                        token = mira.accessToken,
                    ).decode(CrewMemberListDto.serializer())
                    .items
            assertEquals(
                listOf(jonas.userId to MemberRoleDto.OWNER, mira.userId to MemberRoleDto.MEMBER),
                members.map {
                    it.userId to
                        it.role
                },
            )
            val mine = driver.call(ApiRoute.LIST_MY_CREWS, token = mira.accessToken).decode(CrewListDto.serializer())
            assertEquals(2, mine.items.single().memberCount)
        }

    @Test
    fun `a member who is not the owner leaves without a new owner`() =
        runTest {
            val driver = quietDriver()
            val alex = driver.tokensOf(1)
            driver.send(ApiRoute.JOIN_CREW, token = alex.accessToken, value = JoinCrewRequestDto("WIND-4KQ7"))
            driver.call(ApiRoute.TAKE_SEAT, "rid_7f3c", token = alex.accessToken)
            val observer = driver.tokensOf(9)
            driver.send(ApiRoute.JOIN_CREW, token = observer.accessToken, value = JoinCrewRequestDto("WIND-4KQ7"))

            driver.delete(alex.accessToken)

            val tail = driver.events("crw_weekend", observer.accessToken).takeLast(2)
            assertIs<SeatReleasedEventDto>(tail[0])
            assertNull(assertIs<MemberLeftEventDto>(tail[1]).newOwnerId)
            val members =
                driver
                    .call(
                        ApiRoute.LIST_CREW_MEMBERS,
                        "crw_weekend",
                        token = observer.accessToken,
                    ).decode(CrewMemberListDto.serializer())
            assertFalse(members.items.any { it.userId == alex.userId })
            assertEquals(MemberRoleDto.OWNER, members.items.first { it.displayName == "Andrei" }.role)
        }

    @Test
    fun `a crew with nobody left is removed`() =
        runTest {
            val driver = quietDriver()
            val alex = driver.tokensOf(1)
            val crew =
                driver
                    .send(
                        ApiRoute.CREATE_CREW,
                        token = alex.accessToken,
                        value = CreateCrewRequestDto("Lonely Crew"),
                    ).decode(CrewDto.serializer())
            val ride =
                driver
                    .send(
                        ApiRoute.CREATE_RIDE,
                        crew.id,
                        token = alex.accessToken,
                        value = rideRequest(seats = 2),
                    ).decode(RideDto.serializer())
            val jonas = driver.tokensOf(2).accessToken

            driver.delete(alex.accessToken)

            val invite = driver.send(ApiRoute.JOIN_CREW, token = jonas, value = JoinCrewRequestDto(crew.inviteCode))
            assertEquals(404, invite.status)
            assertEquals(ProblemCode.INVITE_INVALID, invite.problem().code)
            assertEquals(404, driver.call(ApiRoute.LIST_CREW_MEMBERS, crew.id, token = jonas).status)
            assertEquals(404, driver.call(ApiRoute.GET_RIDE, ride.id, token = jonas).status)
        }

    @Test
    fun `a ride that has ended stays as it was`() =
        runTest {
            val driver = quietDriver()
            val alex = driver.tokensOf(1)
            val jonas = driver.tokensOf(2)
            val crew =
                driver
                    .send(
                        ApiRoute.CREATE_CREW,
                        token = alex.accessToken,
                        value = CreateCrewRequestDto("Lagoon Kiters"),
                    ).decode(CrewDto.serializer())
            driver.send(ApiRoute.JOIN_CREW, token = jonas.accessToken, value = JoinCrewRequestDto(crew.inviteCode))
            val ride =
                driver
                    .send(
                        ApiRoute.CREATE_RIDE,
                        crew.id,
                        token = alex.accessToken,
                        value = rideRequest(seats = 2),
                    ).decode(RideDto.serializer())
            clock.advanceBy(3.days)
            val alexNow = driver.tokensOf(1).accessToken
            val jonasNow = driver.tokensOf(2).accessToken

            driver.delete(alexNow)

            val kept = driver.call(ApiRoute.GET_RIDE, ride.id, token = jonasNow).decode(RideDto.serializer())
            assertEquals(RideStatusDto.SCHEDULED, kept.status)
            assertNotNull(driver.events(crew.id, jonasNow).lastOrNull { it is MemberLeftEventDto })
        }
}
