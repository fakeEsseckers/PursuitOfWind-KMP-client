package io.github.esseckers.pursuitofwind.feature.profile.presentation.viewmodel

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.error_network
import io.github.esseckers.pursuitofwind.core.ui.Step
import io.github.esseckers.pursuitofwind.data.fake.ControllableClock
import io.github.esseckers.pursuitofwind.data.fake.FakePursuitOfWindServer
import io.github.esseckers.pursuitofwind.data.fake.NetworkMode
import io.github.esseckers.pursuitofwind.data.model.AppLanguage
import io.github.esseckers.pursuitofwind.data.model.WindUnit
import io.github.esseckers.pursuitofwind.data.repository.PreferencesRepository
import io.github.esseckers.pursuitofwind.data.repository.ProfileRepository
import io.github.esseckers.pursuitofwind.data.repository.WindowAlertsRepository
import io.github.esseckers.pursuitofwind.engine.model.RidingHours
import io.github.esseckers.pursuitofwind.engine.model.SkillLevel
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.AlertsUi
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileEdit
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileEffect
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileError
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileField
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileForm
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileIntent
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileState
import io.github.esseckers.pursuitofwind.feature.spotdetail.SATURDAY
import io.github.esseckers.pursuitofwind.feature.spotdetail.alex
import io.github.esseckers.pursuitofwind.feature.spotdetail.at
import io.github.esseckers.pursuitofwind.testing.HeldRequests
import io.github.esseckers.pursuitofwind.testing.releaseMainDispatcher
import io.github.esseckers.pursuitofwind.testing.testGraph
import io.github.esseckers.pursuitofwind.testing.useMainDispatcher
import io.github.esseckers.pursuitofwind.testing.value
import io.ktor.client.engine.HttpClientEngine
import io.ktor.http.HttpMethod
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.koin.core.Koin
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The profile form's view model on the real data layer: the in-app fake backend over HTTP and DataStore. */
@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = ControllableClock(at(SATURDAY, 8))
    private val reads = HeldRequests { it.method == HttpMethod.Get && it.url.encodedPath == "/v1/me/profile" }
    private val koin: Koin =
        testGraph(clock, module { single<HttpClientEngine> { reads.engine(get<FakePursuitOfWindServer>()) } }).koin
    private val server get() = koin.get<FakePursuitOfWindServer>()
    private val profiles get() = koin.get<ProfileRepository>()
    private val alerts get() = koin.get<WindowAlertsRepository>()
    private val viewModels = ViewModelStore()

    @BeforeTest
    fun setMainDispatcher() {
        useMainDispatcher(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        viewModels.clear()
        koin.close()
        releaseMainDispatcher()
    }

    private fun viewModel(): ProfileViewModel =
        ViewModelProvider.create(viewModels, viewModelFactory { initializer { ProfileViewModel(repository = koin.get()) } })[
            ProfileViewModel::class,
        ]

    private fun ProfileViewModel.edit(vararg edits: ProfileEdit) = edits.forEach { onIntent(ProfileIntent.Edit(it)) }

    @Test
    fun `a new rider fills in the form and saving stores the profile`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                assertEquals(ProfileForm(), awaitState { !it.loading }.form)
                viewModel.edit(
                    ProfileEdit.Weight("62,5"),
                    ProfileEdit.Level(SkillLevel.ADVANCED),
                    ProfileEdit.Kite(8.0, owned = true),
                    ProfileEdit.Units(WindUnit.METERS_PER_SECOND),
                    ProfileEdit.RidingFrom(Step.DOWN),
                    ProfileEdit.RidingTo(Step.UP),
                )
                viewModel.onIntent(ProfileIntent.Save)
                awaitState { !it.saving && !it.hasChanges }
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) { assertEquals(ProfileEffect.Saved, awaitItem()) }

            val stored = profiles.profile.first().value
            assertEquals(62.5, stored?.rider?.weightKg)
            assertEquals(SkillLevel.ADVANCED, stored?.rider?.level)
            assertEquals(listOf(8.0), stored?.rider?.quiverM2)
            assertEquals(WindUnit.METERS_PER_SECOND, stored?.windUnit)
            assertEquals(RidingHours(8, 22), stored?.rider?.ridingHours)
        }

    @Test
    fun `a rider the server knows from before the reinstall finds the profile in the form`() =
        runTest(dispatcher) {
            reads.answered = SAVED_BEFORE
            val viewModel = viewModel()
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                assertEquals(ProfileForm(), awaitState { !it.loading }.form)
                viewModel.onIntent(ProfileIntent.FindSaved)
                val found = awaitState { it.form.weightKg == "62.5" }
                assertEquals(setOf(6.0, 8.0, 10.0), found.form.kitesM2)
                // The fields that setting up does not show, too: nothing the rider chose is replaced by a default.
                assertEquals(240, found.form.maxDriveMinutes)
                assertFalse(found.hasChanges)
                viewModel.onIntent(ProfileIntent.FindSaved)
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(1, reads.sent)
        }

    @Test
    fun `a profile that is found late keeps what the rider has typed and fills in all the rest`() =
        runTest(dispatcher) {
            reads.answered = SAVED_BEFORE
            val viewModel = viewModel()
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { !it.loading }
                viewModel.edit(ProfileEdit.Weight("78"))
                viewModel.onIntent(ProfileIntent.FindSaved)
                val found = awaitState { it.inputs.saved != null }
                assertEquals("78", found.form.weightKg)
                assertEquals(setOf(6.0, 8.0, 10.0), found.form.kitesM2)
                // Setting up does not show this one, so "Continue" would save a default over it unseen.
                assertEquals(240, found.form.maxDriveMinutes)
                assertTrue(found.hasChanges)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `continuing before the saved profile is found keeps the choices the form does not show`() =
        runTest(dispatcher) {
            reads.answered = SAVED_BEFORE
            reads.hold()
            val viewModel = viewModel()
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { !it.loading }
                viewModel.onIntent(ProfileIntent.FindSaved)
                viewModel.edit(ProfileEdit.Weight("78"))
                viewModel.edit(ProfileEdit.Kite(9.0, owned = true))
                awaitState { it.validProfile != null }
                reads.awaitHeld()
                viewModel.onIntent(ProfileIntent.Save)
                awaitState { it.saving }
                reads.release()
                awaitState { !it.saving }
                cancelAndIgnoreRemainingEvents()
            }

            val stored =
                profiles.profile
                    .first()
                    .value
                    ?.rider
            assertEquals(78.0, stored?.weightKg)
            assertEquals(listOf(9.0), stored?.quiverM2)
            assertEquals(240.minutes, stored?.maxDrive)
            assertEquals(RidingHours(7, 22), stored?.ridingHours)
        }

    @Test
    fun `an incomplete form shows what to fix and saves nothing`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { !it.loading }
                viewModel.edit(ProfileEdit.Weight("250"))
                viewModel.onIntent(ProfileIntent.Save)
                val invalid = awaitState { it.errors.isNotEmpty() }

                assertEquals(
                    mapOf(ProfileField.WEIGHT to ProfileError.WEIGHT_OUT_OF_RANGE),
                    invalid.errors,
                )
                assertFalse(invalid.saving)
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) { expectNoEvents() }
            assertNull(profiles.profile.first().value)
        }

    @Test
    fun `a saved profile fills the form and saving it unchanged only confirms`() =
        runTest(dispatcher) {
            profiles.save(alex()).value()
            // Any request would fail now, so the confirmation proves nothing was sent.
            server.networkMode = NetworkMode.OFFLINE
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                val loaded = awaitState { !it.loading }
                assertEquals("80", loaded.form.weightKg)
                assertEquals(setOf(7.0, 9.0, 12.0), loaded.form.kitesM2)
                assertFalse(loaded.hasChanges)
                viewModel.onIntent(ProfileIntent.Save)
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) { assertEquals(ProfileEffect.Saved, awaitItem()) }
        }

    @Test
    fun `saving offline says so and keeps the draft and a retry saves it`() =
        runTest(dispatcher) {
            profiles.save(alex()).value()
            server.networkMode = NetworkMode.OFFLINE
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { !it.loading }
                viewModel.edit(ProfileEdit.Weight("78"))
                viewModel.onIntent(ProfileIntent.Save)
                val failed = awaitState { it.saveError != null }
                assertEquals(Res.string.error_network, failed.saveError)
                assertEquals("78", failed.form.weightKg)

                server.networkMode = NetworkMode.NORMAL
                viewModel.onIntent(ProfileIntent.Save)
                awaitState { !it.saving && !it.hasChanges }
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) {
                assertEquals(ProfileEffect.Saved, awaitItem())
                expectNoEvents()
            }
            assertEquals(
                78.0,
                profiles.profile
                    .first()
                    .value
                    ?.rider
                    ?.weightKg,
            )
        }

    @Test
    fun `a language picked is stored at once and shown without saving the form`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { !it.loading }
                viewModel.onIntent(ProfileIntent.ChooseLanguage(AppLanguage.RUSSIAN))
                val russian = awaitState { it.language == AppLanguage.RUSSIAN }

                assertFalse(russian.saving)
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(AppLanguage.RUSSIAN, koin.get<PreferencesRepository>().language.first())
            assertNull(profiles.profile.first().value)
        }

    @Test
    fun `turning the alerts on asks the system once and its yes stores the choice`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { !it.loading }
                viewModel.onIntent(ProfileIntent.SetAlerts(on = true))
                // A second tap while the system's dialog is up asks nothing more.
                viewModel.onIntent(ProfileIntent.SetAlerts(on = true))
                assertEquals(AlertsUi(on = true), awaitState { it.alerts.on }.alerts)
                // Nothing is stored before the system has answered.
                assertFalse(alerts.enabled.first())

                viewModel.onIntent(ProfileIntent.NotificationsChecked(allowed = true))

                awaitState { it.inputs.alertsChosen }
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) {
                assertEquals(ProfileEffect.AskForNotifications, awaitItem())
                expectNoEvents()
            }
            assertEquals(true, alerts.enabled.first())
        }

    @Test
    fun `a no from the system stores nothing and the wish stands until the system allows notifications`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { !it.loading }
                viewModel.onIntent(ProfileIntent.SetAlerts(on = true))
                viewModel.onIntent(ProfileIntent.NotificationsChecked(allowed = false))
                assertEquals(AlertsUi(on = true, blocked = true), awaitState { it.alerts.blocked }.alerts)
                assertFalse(alerts.enabled.first())

                viewModel.onIntent(ProfileIntent.OpenNotificationSettings)
                // Back from the system's settings, where the rider allowed them: the wish becomes the choice.
                viewModel.onIntent(ProfileIntent.NotificationsChecked(allowed = true))

                assertEquals(AlertsUi(on = true), awaitState { it.inputs.alertsChosen }.alerts)
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) {
                assertEquals(ProfileEffect.AskForNotifications, awaitItem())
                assertEquals(ProfileEffect.OpenNotificationSettings, awaitItem())
            }
            assertEquals(true, alerts.enabled.first())
        }

    @Test
    fun `a wish the system refused is taken back with the switch and stays gone when notifications are allowed later`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { !it.loading }
                viewModel.onIntent(ProfileIntent.SetAlerts(on = true))
                viewModel.onIntent(ProfileIntent.NotificationsChecked(allowed = false))
                awaitState { it.alerts.blocked }

                viewModel.onIntent(ProfileIntent.SetAlerts(on = false))
                assertEquals(AlertsUi(), awaitState { !it.alerts.on }.alerts)
                viewModel.onIntent(ProfileIntent.NotificationsChecked(allowed = true))

                assertEquals(AlertsUi(), awaitState { it.inputs.notificationsAllowed == true }.alerts)
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(false, alerts.enabled.first())
        }

    @Test
    fun `saving the profile does not take back a wish the system refused`() =
        runTest(dispatcher) {
            profiles.save(alex()).value()
            val viewModel = viewModel()
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { !it.loading }
                viewModel.onIntent(ProfileIntent.SetAlerts(on = true))
                viewModel.onIntent(ProfileIntent.NotificationsChecked(allowed = false))
                awaitState { it.alerts.blocked }

                // The settings file holds the profile too, so the stored choice is emitted again.
                viewModel.edit(ProfileEdit.Weight("78"))
                viewModel.onIntent(ProfileIntent.Save)
                val saved = awaitState { !it.saving && !it.hasChanges && it.form.weightKg == "78" }

                assertEquals(AlertsUi(on = true, blocked = true), saved.alerts)
                cancelAndIgnoreRemainingEvents()
            }
        }

    @Test
    fun `alerts chosen earlier that the system stopped showing say so and turn off without asking`() =
        runTest(dispatcher) {
            alerts.setEnabled(true).value()
            val viewModel = viewModel()
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                viewModel.onIntent(ProfileIntent.NotificationsChecked(allowed = false))
                assertEquals(AlertsUi(on = true, blocked = true), awaitState { !it.loading && it.alerts.blocked }.alerts)

                viewModel.onIntent(ProfileIntent.SetAlerts(on = false))

                assertEquals(AlertsUi(), awaitState { !it.alerts.on }.alerts)
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) { expectNoEvents() }
            assertEquals(false, alerts.enabled.first())
        }

    @Test
    fun `notifications the system shows turn nothing on by themselves`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { !it.loading }
                viewModel.onIntent(ProfileIntent.NotificationsChecked(allowed = true))
                assertEquals(AlertsUi(), awaitState { it.inputs.notificationsAllowed == true }.alerts)
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(false, alerts.enabled.first())
        }

    @Test
    fun `rental kites switched on before a profile exists are stored at once and change nothing in the form`() =
        runTest(dispatcher) {
            val viewModel = viewModel()
            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                val before = awaitState { !it.loading }
                viewModel.onIntent(ProfileIntent.SetRentalKites(on = true))
                val rented = awaitState { it.rentalKites }

                assertEquals(before.form, rented.form)
                assertEquals(before.hasChanges, rented.hasChanges)
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(true, profiles.rentalKites.first())
            assertNull(profiles.profile.first().value)
        }

    @Test
    fun `rental kites keep the own kites in the form and are no change to save`() =
        runTest(dispatcher) {
            profiles.save(alex()).value()
            // Any request would fail now, so the confirmation proves nothing was sent.
            server.networkMode = NetworkMode.OFFLINE
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { !it.loading }
                viewModel.onIntent(ProfileIntent.SetRentalKites(on = true))
                val rented = awaitState { it.rentalKites }

                assertEquals(setOf(7.0, 9.0, 12.0), rented.form.kitesM2)
                assertFalse(rented.hasChanges)
                viewModel.onIntent(ProfileIntent.Save)
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) { assertEquals(ProfileEffect.Saved, awaitItem()) }
        }

    @Test
    fun `a save while renting succeeds with the own kites and save is off again afterwards`() =
        runTest(dispatcher) {
            profiles.save(alex()).value()
            profiles.setRentalKites(true).value()
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { !it.loading && it.rentalKites }
                viewModel.edit(ProfileEdit.Weight("78"))
                assertEquals(true, awaitState { it.hasChanges }.hasChanges)
                viewModel.onIntent(ProfileIntent.Save)
                val saved =
                    awaitState {
                        !it.saving && !it.hasChanges && it.inputs.saved
                            ?.own
                            ?.weightKg == 78.0
                    }

                assertNull(saved.saveError)
                assertEquals(true, saved.rentalKites)
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) { assertEquals(ProfileEffect.Saved, awaitItem()) }
            profiles.refresh().value()
            val stored = profiles.profile.first().value
            assertEquals(78.0, stored?.own?.weightKg)
            assertEquals(listOf(7.0, 9.0, 12.0), stored?.own?.quiverM2)
        }

    @Test
    fun `switching rental kites off brings the own kites back`() =
        runTest(dispatcher) {
            profiles.save(alex()).value()
            profiles.setRentalKites(true).value()
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                assertEquals(true, awaitState { !it.loading && it.rentalKites }.rentalKites)
                viewModel.onIntent(ProfileIntent.SetRentalKites(on = false))
                val own = awaitState { !it.rentalKites }

                assertEquals(setOf(7.0, 9.0, 12.0), own.form.kitesM2)
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(false, profiles.rentalKites.first())
        }

    @Test
    fun `the app graph creates the view model of the profile form`() =
        runTest(dispatcher) {
            val fromGraph = ViewModelProvider.create(viewModels, viewModelFactory { initializer { koin.get<ProfileViewModel>() } })

            assertIs<ProfileViewModel>(fromGraph[ProfileViewModel::class])
        }

    private suspend fun ReceiveTurbine<ProfileState>.awaitState(predicate: (ProfileState) -> Boolean): ProfileState {
        while (true) {
            val state = awaitItem()
            if (predicate(state)) return state
        }
    }

    private companion object {
        /** The second example of `RiderProfile` in the contract. */
        const val SAVED_BEFORE =
            """{"weightKg":62.5,"level":"ADVANCED","quiverM2":[6,8,10],"minWindMps":6.2,"maxWindMps":17.5,"minSessionMinutes":90,""" +
                """"maxDriveMinutes":240,"ridingFromHour":7,"ridingToHour":22,"windUnit":"METERS_PER_SECOND"}"""

        /** Room, DataStore and the HTTP engine run on real threads here; leave room for a cold JVM on CI. */
        val TURBINE_TIMEOUT = 10.seconds
    }
}
