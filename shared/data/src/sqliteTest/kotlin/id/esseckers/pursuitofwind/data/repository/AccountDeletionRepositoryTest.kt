package id.esseckers.pursuitofwind.data.repository

import id.esseckers.pursuitofwind.contract.AnonymousSignInRequestDto
import id.esseckers.pursuitofwind.contract.ApiRoute
import id.esseckers.pursuitofwind.contract.PlatformDto
import id.esseckers.pursuitofwind.data.fake.FakeApiDriver
import id.esseckers.pursuitofwind.data.fake.NetworkMode
import id.esseckers.pursuitofwind.data.internal.mapping.UnsentWindReport
import id.esseckers.pursuitofwind.data.internal.mapping.toReport
import id.esseckers.pursuitofwind.data.model.AppError
import id.esseckers.pursuitofwind.data.model.AppLanguage
import id.esseckers.pursuitofwind.data.model.NotifiedWindow
import id.esseckers.pursuitofwind.data.model.Outcome
import id.esseckers.pursuitofwind.data.model.PlannedSession
import id.esseckers.pursuitofwind.data.model.WindAnswer
import id.esseckers.pursuitofwind.data.network.answerLost
import id.esseckers.pursuitofwind.data.network.forwardingEngine
import id.esseckers.pursuitofwind.engine.model.WindSpeed
import kotlinx.coroutines.flow.first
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
import kotlin.time.Duration.Companion.hours

/** `AccountRepository.deleteAccount()` on the real data layer over the fake backend. */
class AccountDeletionRepositoryTest {
    /** A rider with a profile, a spot, announced windows, a session to ask about, an unsent answer, a language and the alerts on. */
    private suspend fun DataHarness.settleIn() {
        profiles.save(ALEX).value()
        val spot = addSpot()
        spots.refresh().value()
        forecasts.refresh(spot.id).value()
        preferences.setLanguage(AppLanguage.RUSSIAN).value()
        alerts.setEnabled(true).value()
        val start = clock.now() + 5.hours
        alerts.saveNotified(listOf(NotifiedWindow(spot.id, LocalDate(2026, 7, 16), start, start + 3.hours))).value()
        val session = PlannedSession(spot.id, start, start + 3.hours, WindSpeed(8.0), WindSpeed(10.0), askAt = start + 3.hours)
        reports.plan(session).value()
        settings.answerPlannedSession(UnsentWindReport(spot.id, "key", session.toReport(WindAnswer.WEAKER))) { it }
        assertTrue(preferences.claimLocationAsk().value())
        tables().forEach { assertTrue(rows(it) > 0, it) }
    }

    @Test
    fun `the device forgets the user and keeps what is the phone's`() =
        runTest {
            world {
                val alex = device()
                alex.settleIn()
                alex.spots.setInForecast(alex.cachedSpots().first().id, inForecast = false).value()
                val oldUser = alex.account.userId.value

                alex.account.deleteAccount().value()

                assertNotNull(oldUser)
                assertEquals(emptySet(), alex.settings.spotsLeftOut.first())
                assertNull(alex.account.userId.value)
                assertNull(alex.network.tokens.read("session"))
                assertNull(alex.network.tokens.read("installation_id"))
                alex.tables().forEach { assertEquals(0, alex.rows(it), it) }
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
                assertEquals(emptyList(), alex.cachedSpots())
                assertFalse(alex.alerts.enabled.first())
                assertEquals(emptyList(), alex.alerts.notified().value())
                assertEquals(emptyList(), alex.reports.planned.first())
                assertEquals(emptyList(), alex.settings.unsentWindReports())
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
                alex.spots.refresh().value()
                alex.profiles.refresh().value()
                assertEquals(emptyList(), alex.cachedSpots())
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
                alex.tables().forEach { assertTrue(alex.rows(it) > 0, it) }
                assertEquals(
                    ALEX.own.weightKg,
                    alex.profiles.profile
                        .first()
                        .value
                        ?.own
                        ?.weightKg,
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
                alex.tables().forEach { assertEquals(0, alex.rows(it), it) }
            }
        }
}
