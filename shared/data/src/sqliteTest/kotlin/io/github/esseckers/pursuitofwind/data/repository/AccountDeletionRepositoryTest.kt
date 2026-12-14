package io.github.esseckers.pursuitofwind.data.repository

import androidx.room3.useReaderConnection
import io.github.esseckers.pursuitofwind.contract.AnonymousSignInRequestDto
import io.github.esseckers.pursuitofwind.contract.ApiRoute
import io.github.esseckers.pursuitofwind.contract.PlatformDto
import io.github.esseckers.pursuitofwind.data.fake.FakeApiDriver
import io.github.esseckers.pursuitofwind.data.fake.NetworkMode
import io.github.esseckers.pursuitofwind.data.fake.THURSDAY_MORNING
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.AppLanguage
import io.github.esseckers.pursuitofwind.data.model.MemberRole
import io.github.esseckers.pursuitofwind.data.model.NotifiedWindow
import io.github.esseckers.pursuitofwind.data.model.Outcome
import io.github.esseckers.pursuitofwind.data.model.RidePlan
import io.github.esseckers.pursuitofwind.data.model.RideStatus
import io.github.esseckers.pursuitofwind.data.network.answerLost
import io.github.esseckers.pursuitofwind.data.network.forwardingEngine
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.ktor.http.HttpMethod
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** `AccountRepository.deleteAccount()` on the real data layer over the fake backend. */
class AccountDeletionRepositoryTest {
    private val saltLagoon = SpotId("salt-lagoon")

    private suspend fun DataHarness.rows(table: String): Int =
        database.useReaderConnection { connection ->
            connection.usePrepared("SELECT COUNT(*) FROM $table") { statement ->
                statement.step()
                statement.getLong(0).toInt()
            }
        }

    private fun plan(seats: Int) =
        RidePlan(
            spotId = saltLagoon,
            windowStart = THURSDAY_MORNING + 2.days + 5.hours,
            windowEnd = THURSDAY_MORNING + 2.days + 9.hours,
            departAt = THURSDAY_MORNING + 2.days + 2.hours,
            meetingPoint = "Station",
            seatsTotal = seats,
        )

    /** A rider with a profile, a followed spot, a crew, announced windows, a language and the alerts on. */
    private suspend fun DataHarness.settleIn() {
        profiles.save(ALEX).value()
        spots.refreshCatalog().value()
        spots.follow(saltLagoon, drive = 160.minutes, favorite = true).value()
        forecasts.refresh(saltLagoon).value()
        crews.join("WIND-4KQ7").value()
        crews.sync("crw_weekend").value()
        preferences.setLanguage(AppLanguage.RUSSIAN).value()
        alerts.setEnabled(true).value()
        val start = clock.now() + 5.hours
        alerts.saveNotified(listOf(NotifiedWindow(saltLagoon, LocalDate(2026, 7, 16), start, start + 3.hours))).value()
        assertTrue(preferences.claimLocationAsk().value())
        CacheOwnership.USER_TABLES.forEach { assertTrue(rows(it) > 0, it) }
    }

    @Test
    fun `the device forgets the user and keeps what is the phone's`() =
        runTest {
            world {
                val alex = device()
                alex.settleIn()
                val oldUser = alex.account.userId.value

                alex.account.deleteAccount().value()

                assertNotNull(oldUser)
                assertNull(alex.account.userId.value)
                assertNull(alex.network.tokens.read("session"))
                assertNull(alex.network.tokens.read("installation_id"))
                CacheOwnership.USER_TABLES.forEach { assertEquals(0, alex.rows(it), it) }
                CacheOwnership.SHARED_TABLES.forEach { assertTrue(alex.rows(it) > 0, it) }
                assertNull(
                    alex.profiles.profile
                        .first()
                        .value,
                )
                assertNull(
                    alex.profiles.profile
                        .first()
                        .updatedAt,
                )
                assertEquals(
                    emptyList(),
                    alex.spots.mySpots
                        .first()
                        .value,
                )
                assertFalse(alex.alerts.enabled.first())
                assertEquals(emptyList(), alex.alerts.notified().value())
                assertEquals(AppLanguage.RUSSIAN, alex.preferences.language.first())
                assertFalse(alex.preferences.claimLocationAsk().value())
                assertNull(alex.settings.cacheOwner())
            }
        }

    @Test
    fun `the next call signs in as a new user with nothing of the old one`() =
        runTest {
            world {
                val alex = device()
                alex.settleIn()
                val oldUser = alex.account.userId.value
                alex.account.deleteAccount().value()

                val newUser = alex.account.signIn().value()

                assertNotEquals(oldUser, newUser)
                assertEquals(newUser, alex.account.userId.value)
                alex.crews.refreshCrews().value()
                alex.spots.refreshMySpots().value()
                alex.profiles.refresh().value()
                assertEquals(
                    emptyList(),
                    alex.crews.crews
                        .first()
                        .value,
                )
                assertEquals(
                    emptyList(),
                    alex.spots.mySpots
                        .first()
                        .value,
                )
                assertNull(
                    alex.profiles.profile
                        .first()
                        .value,
                )
            }
        }

    @Test
    fun `a failure changes nothing on the device`() =
        runTest {
            world {
                val alex = device()
                alex.settleIn()
                val user = alex.account.userId.value

                server.networkMode = NetworkMode.OFFLINE
                val failed = alex.account.deleteAccount()
                server.networkMode = NetworkMode.NORMAL

                assertEquals(AppError.Network, assertIs<Outcome.Failure>(failed).error)
                assertEquals(user, alex.account.userId.value)
                assertNotNull(alex.network.tokens.read("session"))
                assertNotNull(alex.network.tokens.read("installation_id"))
                CacheOwnership.USER_TABLES.forEach { assertTrue(alex.rows(it) > 0, it) }
                assertEquals(
                    "Alex",
                    alex.profiles.profile
                        .first()
                        .value
                        ?.displayName,
                )
                assertTrue(alex.alerts.enabled.first())
                assertEquals(
                    1,
                    alex.alerts
                        .notified()
                        .value()
                        .size,
                )
                // Nothing was deleted on the server either.
                assertEquals(user, alex.account.signIn().value())
            }
        }

    @Test
    fun `a lost answer ends with no account and no loop`() =
        runTest {
            world {
                val seen = mutableListOf<Int>()
                var lostOnce = false
                val engine =
                    forwardingEngine(server) { request, forward ->
                        val answer = forward()
                        if (request.url.encodedPath == ApiRoute.DELETE_ACCOUNT.path) seen += answer.statusCode.value
                        if (request.url.encodedPath == ApiRoute.DELETE_ACCOUNT.path && !lostOnce) {
                            lostOnce = true
                            answerLost()
                        } else {
                            answer
                        }
                    }
                val alex = device(engine)
                alex.settleIn()
                val installation = alex.network.tokens.read("installation_id")

                val result = alex.account.deleteAccount()

                assertIs<Outcome.Success<Unit>>(result)
                // The server deleted (204), refused the retry as the user was gone (401), then deleted the new empty user.
                assertEquals(listOf(204, 401, 204), seen)
                assertNull(alex.account.userId.value)
                val driver = FakeApiDriver(server)
                val request = AnonymousSignInRequestDto(requireNotNull(installation), PlatformDto.ANDROID)
                val again = driver.send(ApiRoute.SIGN_IN_ANONYMOUSLY, token = null, value = request)
                assertEquals(201, again.status)
            }
        }

    @Test
    fun `a device that cannot forget still says the account is deleted and the next sign-in drops what was left`() =
        runTest {
            world {
                val alex = device()
                alex.settleIn()
                val oldUser = alex.account.userId.value
                alex.disk.full = true

                // The server deleted the account; that the settings and the tables could not be written is not "failed".
                alex.account.deleteAccount().value()

                assertNull(alex.account.userId.value)
                assertNotNull(
                    alex.profiles.profile
                        .first()
                        .value,
                )
                alex.disk.full = false
                assertNotEquals(oldUser, alex.account.signIn().value())
                assertNull(
                    alex.profiles.profile
                        .first()
                        .value,
                )
                CacheOwnership.USER_TABLES.forEach { assertEquals(0, alex.rows(it), it) }
            }
        }

    @Test
    fun `the crew sees the member leave and the rides cancelled`() =
        runTest {
            world {
                val alex = device()
                val jonas = device()
                alex.profiles.save(ALEX).value()
                jonas.profiles.save(ALEX.copy(displayName = "Jonas")).value()
                val crew = alex.crews.create("Lagoon Kiters").value()
                jonas.crews.join(crew.inviteCode).value()
                val ride = alex.rides.offer(crew.id, plan(seats = 2)).value()
                jonas.crews.sync(crew.id).value()
                assertEquals(
                    RideStatus.SCHEDULED,
                    jonas.rides
                        .rides(crew.id)
                        .first()
                        .value
                        .single { it.id == ride.id }
                        .status,
                )

                alex.account.deleteAccount().value()
                jonas.crews.sync(crew.id).value()

                val members =
                    jonas.crews
                        .members(crew.id)
                        .first()
                        .value
                assertEquals(listOf("Jonas" to MemberRole.OWNER), members.map { it.displayName to it.role })
                assertEquals(
                    1,
                    jonas.crews.crews
                        .first()
                        .value
                        .single()
                        .memberCount,
                )
                assertEquals(
                    RideStatus.CANCELLED,
                    jonas.rides
                        .rides(crew.id)
                        .first()
                        .value
                        .single { it.id == ride.id }
                        .status,
                )
            }
        }

    @Test
    fun `a members list fetched before a member left does not bring the member back`() =
        runTest {
            val test = this
            world {
                val alex = device()
                var onTheWay: (suspend () -> Unit)? = null
                val jonas =
                    device(
                        forwardingEngine(server) { request, forward ->
                            val answer = forward()
                            if (request.method == HttpMethod.Get && request.url.encodedPath.endsWith("/members")) {
                                onTheWay?.also { onTheWay = null }?.invoke()
                            }
                            answer
                        },
                    )
                alex.profiles.save(ALEX).value()
                jonas.profiles.save(ALEX.copy(displayName = "Jonas")).value()
                val crew = alex.crews.create("Lagoon Kiters").value()
                jonas.crews.join(crew.inviteCode).value()
                jonas.crews.sync(crew.id).value()
                var sync: Job? = null
                // The list, with Alex in it, is on its way to Jonas when Alex deletes the account and Jonas's sync starts.
                onTheWay = {
                    alex.account.deleteAccount().value()
                    sync = test.launch { jonas.crews.sync(crew.id).value() }
                    test.testScheduler.advanceTimeBy(1.seconds)
                    test.testScheduler.runCurrent()
                }

                jonas.crews.refreshMembers(crew.id).value()
                sync?.join()

                val members =
                    jonas.crews
                        .members(crew.id)
                        .first()
                        .value
                assertEquals(listOf("Jonas" to MemberRole.OWNER), members.map { it.displayName to it.role })
            }
        }
}
