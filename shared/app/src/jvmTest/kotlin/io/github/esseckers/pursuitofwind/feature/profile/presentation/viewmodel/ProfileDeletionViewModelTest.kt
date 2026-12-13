package io.github.esseckers.pursuitofwind.feature.profile.presentation.viewmodel

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import io.github.esseckers.pursuitofwind.core.AppFeatures
import io.github.esseckers.pursuitofwind.data.fake.ControllableClock
import io.github.esseckers.pursuitofwind.data.fake.FakePursuitOfWindServer
import io.github.esseckers.pursuitofwind.data.fake.NetworkMode
import io.github.esseckers.pursuitofwind.data.repository.AccountRepository
import io.github.esseckers.pursuitofwind.data.repository.ProfileRepository
import io.github.esseckers.pursuitofwind.data.repository.WindowAlertsRepository
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.AccountDeletionUi
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileEdit
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileEffect
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileIntent
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileState
import io.github.esseckers.pursuitofwind.feature.spotdetail.SATURDAY
import io.github.esseckers.pursuitofwind.feature.spotdetail.alex
import io.github.esseckers.pursuitofwind.feature.spotdetail.at
import io.github.esseckers.pursuitofwind.testing.HeldRequests
import io.github.esseckers.pursuitofwind.testing.releaseMainDispatcher
import io.github.esseckers.pursuitofwind.testing.testGraph
import io.github.esseckers.pursuitofwind.testing.value
import io.ktor.client.engine.HttpClientEngine
import io.ktor.http.HttpMethod
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.koin.core.Koin
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** Deleting the account from the profile form, on the real data layer: the in-app fake backend over HTTP and DataStore. */
@OptIn(ExperimentalCoroutinesApi::class)
class ProfileDeletionViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = ControllableClock(at(SATURDAY, 8))
    private val deletes = HeldRequests { it.method == HttpMethod.Delete && it.url.encodedPath == "/v1/me" }
    private val saves = HeldRequests { it.method == HttpMethod.Put && it.url.encodedPath == "/v1/me/profile" }
    private var crew = false
    private val lazyKoin =
        lazy {
            testGraph(
                clock,
                module { single<HttpClientEngine> { deletes.engine(saves.engine(get<FakePursuitOfWindServer>())) } },
                features = AppFeatures(crew = crew),
            ).koin
        }
    private val koin: Koin by lazyKoin
    private val server get() = koin.get<FakePursuitOfWindServer>()
    private val profiles get() = koin.get<ProfileRepository>()
    private val account get() = koin.get<AccountRepository>()
    private val viewModels = ViewModelStore()

    @BeforeTest
    fun setMainDispatcher() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        viewModels.clear()
        if (lazyKoin.isInitialized()) koin.close()
        releaseMainDispatcher()
    }

    private fun viewModel(): ProfileViewModel =
        ViewModelProvider.create(viewModels, viewModelFactory { initializer { ProfileViewModel(repository = koin.get()) } })[
            ProfileViewModel::class,
        ]

    private suspend fun ReceiveTurbine<ProfileState>.awaitState(predicate: (ProfileState) -> Boolean): ProfileState {
        while (true) {
            val state = awaitItem()
            if (predicate(state)) return state
        }
    }

    @Test
    fun `deleting forgets the rider once, raises the effect once and a later call signs in as someone else`() =
        runTest(dispatcher) {
            profiles.save(alex()).value()
            koin.get<WindowAlertsRepository>().setEnabled(true).value()
            val oldUser = account.userId.value
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { !it.loading }
                viewModel.onIntent(ProfileIntent.AskToDeleteAccount)
                assertEquals(AccountDeletionUi(mentionsCrew = false), awaitState { it.deletion != null }.deletion)
                viewModel.onIntent(ProfileIntent.ConfirmDeleteAccount)
                val done = awaitState { it.inputs.deleted }

                // The dialog stays as it is, deleting, and the form is not wiped by the data that says "nothing" now.
                assertEquals(AccountDeletionUi(mentionsCrew = false, deleting = true), done.deletion)
                assertEquals("Alex", done.form.name)
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) {
                assertEquals(ProfileEffect.AccountDeleted, awaitItem())
                expectNoEvents()
            }

            assertNotNull(oldUser)
            assertNull(profiles.profile.first().value)
            assertFalse(koin.get<WindowAlertsRepository>().enabled.first())
            assertNull(account.userId.value)
            assertNotEquals(oldUser, account.signIn().value())
            assertEquals(1, deletes.sent)
            assertEquals("Alex", viewModel.state.value.form.name)
            assertFalse(viewModel.state.value.loading)
        }

    @Test
    fun `offline the dialog says so and nothing is forgotten, and a retry once online goes through`() =
        runTest(dispatcher) {
            profiles.save(alex()).value()
            val oldUser = account.userId.value
            server.networkMode = NetworkMode.OFFLINE
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { !it.loading }
                viewModel.onIntent(ProfileIntent.AskToDeleteAccount)
                viewModel.onIntent(ProfileIntent.ConfirmDeleteAccount)
                val failed = awaitState { it.deletion?.failed == true }

                assertEquals(AccountDeletionUi(mentionsCrew = false, deleting = false, failed = true), failed.deletion)
                assertFalse(failed.inputs.deleted)
                assertEquals(oldUser, account.userId.value)
                assertEquals(
                    "Alex",
                    profiles.profile
                        .first()
                        .value
                        ?.displayName,
                )

                server.networkMode = NetworkMode.NORMAL
                viewModel.onIntent(ProfileIntent.ConfirmDeleteAccount)
                awaitState { it.inputs.deleted }
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) {
                assertEquals(ProfileEffect.AccountDeleted, awaitItem())
                expectNoEvents()
            }
            assertNull(account.userId.value)
            assertNull(profiles.profile.first().value)
        }

    @Test
    fun `cancelling closes the dialog and sends nothing`() =
        runTest(dispatcher) {
            profiles.save(alex()).value()
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { !it.loading }
                viewModel.onIntent(ProfileIntent.AskToDeleteAccount)
                awaitState { it.deletion != null }
                viewModel.onIntent(ProfileIntent.DismissDeleteDialog)
                assertNull(awaitState { it.deletion == null }.deletion)
                // Confirming a dialog that is closed does nothing either.
                viewModel.onIntent(ProfileIntent.ConfirmDeleteAccount)
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) { expectNoEvents() }
            assertEquals(0, deletes.sent)
            assertNotNull(account.userId.value)
        }

    @Test
    fun `a second Delete while the request runs sends no second request and cancel does not close the dialog`() =
        runTest(dispatcher) {
            profiles.save(alex()).value()
            val viewModel = viewModel()
            deletes.hold()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { !it.loading }
                viewModel.onIntent(ProfileIntent.AskToDeleteAccount)
                viewModel.onIntent(ProfileIntent.ConfirmDeleteAccount)
                viewModel.onIntent(ProfileIntent.ConfirmDeleteAccount)
                awaitState { it.deletion?.deleting == true }
                deletes.awaitHeld()
                viewModel.onIntent(ProfileIntent.ConfirmDeleteAccount)
                viewModel.onIntent(ProfileIntent.DismissDeleteDialog)
                assertEquals(
                    true,
                    viewModel.state.value.deletion
                        ?.deleting,
                )

                deletes.release()
                awaitState { it.inputs.deleted }
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) {
                assertEquals(ProfileEffect.AccountDeleted, awaitItem())
                expectNoEvents()
            }
            assertEquals(1, deletes.sent)
        }

    @Test
    fun `Delete waits for a save on its way, so no profile is written after the deletion`() =
        runTest(dispatcher) {
            profiles.save(alex()).value()
            val savedBefore = saves.sent
            val viewModel = viewModel()
            saves.hold()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { !it.loading }
                viewModel.onIntent(ProfileIntent.Edit(ProfileEdit.Weight("78")))
                viewModel.onIntent(ProfileIntent.Save)
                awaitState { it.saving }
                saves.awaitHeld()
                viewModel.onIntent(ProfileIntent.AskToDeleteAccount)
                viewModel.onIntent(ProfileIntent.ConfirmDeleteAccount)
                assertEquals(0, deletes.sent)
                assertEquals(
                    false,
                    viewModel.state.value.deletion
                        ?.deleting,
                )

                saves.release()
                awaitState { !it.saving && it.deletion != null }
                viewModel.onIntent(ProfileIntent.ConfirmDeleteAccount)
                awaitState { it.inputs.deleted }
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(savedBefore + 1, saves.sent)
            assertEquals(1, deletes.sent)
            assertNull(profiles.profile.first().value)
        }

    @Test
    fun `an open dialog takes no save and no alerts, so nothing is written for a rider who is going`() =
        runTest(dispatcher) {
            profiles.save(alex()).value()
            val savedBefore = saves.sent
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { !it.loading }
                viewModel.onIntent(ProfileIntent.AskToDeleteAccount)
                awaitState { it.deletion != null }
                viewModel.onIntent(ProfileIntent.Edit(ProfileEdit.Weight("78")))
                viewModel.onIntent(ProfileIntent.Save)
                viewModel.onIntent(ProfileIntent.SetAlerts(on = true))
                viewModel.onIntent(ProfileIntent.NotificationsChecked(allowed = true))
                cancelAndIgnoreRemainingEvents()
            }
            viewModel.effects.test(timeout = TURBINE_TIMEOUT) { expectNoEvents() }
            assertEquals(savedBefore, saves.sent)
            assertFalse(koin.get<WindowAlertsRepository>().enabled.first())
            assertFalse(viewModel.state.value.saving)
        }

    @Test
    fun `a deletion the screen leaves halfway still ends and the device forgets the rider`() =
        runTest(dispatcher) {
            profiles.save(alex()).value()
            val viewModel = viewModel()
            deletes.hold()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { !it.loading }
                viewModel.onIntent(ProfileIntent.AskToDeleteAccount)
                viewModel.onIntent(ProfileIntent.ConfirmDeleteAccount)
                awaitState { it.deletion?.deleting == true }
                deletes.awaitHeld()
                cancelAndIgnoreRemainingEvents()
            }
            // The app takes the screen away with the request in flight (a link opens another screen): its ViewModel goes.
            viewModels.clear()
            deletes.release()

            withContext(Dispatchers.Default) { withTimeout(TURBINE_TIMEOUT) { profiles.profile.first { it.value == null } } }
            assertNull(account.userId.value)
            assertEquals(1, deletes.sent)
        }

    @Test
    fun `the crew sentence is in the state only while the crew is switched on`() =
        runTest(dispatcher) {
            crew = true
            val viewModel = viewModel()

            viewModel.state.test(timeout = TURBINE_TIMEOUT) {
                awaitState { !it.loading }
                viewModel.onIntent(ProfileIntent.AskToDeleteAccount)
                assertTrue(awaitState { it.deletion != null }.deletion?.mentionsCrew == true)
                cancelAndIgnoreRemainingEvents()
            }
        }

    private companion object {
        /** Room, DataStore and the HTTP engine run on real threads here; leave room for a cold JVM on CI. */
        val TURBINE_TIMEOUT = 10.seconds
    }
}
