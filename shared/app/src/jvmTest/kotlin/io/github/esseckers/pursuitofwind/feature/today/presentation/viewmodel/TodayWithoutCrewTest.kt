package io.github.esseckers.pursuitofwind.feature.today.presentation.viewmodel

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.cash.turbine.ReceiveTurbine
import app.cash.turbine.test
import io.github.esseckers.pursuitofwind.core.AppFeatures
import io.github.esseckers.pursuitofwind.data.fake.ControllableClock
import io.github.esseckers.pursuitofwind.data.fake.FakePursuitOfWindServer
import io.github.esseckers.pursuitofwind.data.repository.CrewRepository
import io.github.esseckers.pursuitofwind.data.repository.ProfileRepository
import io.github.esseckers.pursuitofwind.data.repository.SpotRepository
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.today.BERLIN
import io.github.esseckers.pursuitofwind.feature.today.SATURDAY
import io.github.esseckers.pursuitofwind.feature.today.THURSDAY_8AM
import io.github.esseckers.pursuitofwind.feature.today.alex
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.DayUi
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.TodayState
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.TodayState.Content
import io.github.esseckers.pursuitofwind.testing.HeldRequests
import io.github.esseckers.pursuitofwind.testing.releaseMainDispatcher
import io.github.esseckers.pursuitofwind.testing.testGraph
import io.github.esseckers.pursuitofwind.testing.value
import io.ktor.client.engine.HttpClientEngine
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.koin.core.Koin
import org.koin.dsl.module
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds

/**
 * Today with the crew switched off, on the real data layer: a rider who belongs to a crew with a ride still sees plain
 * GO cards, and the crew is never asked for.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TodayWithoutCrewTest {
    private val dispatcher = StandardTestDispatcher()
    private val clock = ControllableClock(THURSDAY_8AM)
    private val crewReads =
        HeldRequests {
            (it.method == HttpMethod.Get && it.url.encodedPath.startsWith("/v1/crews")) || it.url.encodedPath.startsWith("/v1/rides")
        }
    private val koin: Koin =
        testGraph(
            clock,
            module { single<HttpClientEngine> { crewReads.engine(get<FakePursuitOfWindServer>()) } },
            features = AppFeatures(crew = false),
        ).koin
    private val viewModels = ViewModelStore()

    @BeforeTest
    fun setMainDispatcher() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        viewModels.clear()
        koin.close()
        releaseMainDispatcher()
    }

    private fun viewModel(): TodayViewModel =
        ViewModelProvider.create(
            viewModels,
            viewModelFactory { initializer { TodayViewModel(repository = koin.get(), clock = clock, riderZone = BERLIN) } },
        )[
            TodayViewModel::class,
        ]

    @Test
    fun `a GO day of a rider in a crew has no ride and no offer and the crew is never fetched`() =
        runTest(dispatcher) {
            koin.get<ProfileRepository>().save(alex()).value()
            koin.get<SpotRepository>().follow(SpotId("nordstrand-bay"), 2.hours, favorite = true).value()
            koin.get<CrewRepository>().join("WIND-4KQ7").value()
            val before = crewReads.sent

            viewModel().state.test(timeout = TURBINE_TIMEOUT) {
                val ready = awaitState { it.days().size == 3 && !it.isRefreshing }
                val days = ready.days().map { assertIs<DayUi.Go>(it) }

                assertTrue(days.all { it.rides.isEmpty() && !it.hasCrew && it.offer == null }, "Cards: $days")
                assertFalse(ready.crewFailed)
                cancelAndIgnoreRemainingEvents()
            }
            assertEquals(before, crewReads.sent, "Today asked the server for crews or rides")
        }

    @Test
    fun `a failing crew cannot put a banner on Today`() =
        runTest(dispatcher) {
            koin.get<ProfileRepository>().save(alex()).value()
            koin.get<SpotRepository>().follow(SpotId("nordstrand-bay"), 2.hours, favorite = true).value()
            crewReads.refused = HttpStatusCode.InternalServerError

            viewModel().state.test(timeout = TURBINE_TIMEOUT) {
                val ready = awaitState { it.days().size == 3 && !it.isRefreshing }

                assertFalse(ready.crewFailed)
                assertEquals(null, ready.notice)
                cancelAndIgnoreRemainingEvents()
            }
        }

    private suspend fun ReceiveTurbine<TodayState>.awaitState(predicate: (TodayState) -> Boolean): TodayState {
        while (true) {
            val state = awaitItem()
            if (predicate(state)) return state
        }
    }

    private fun TodayState.days(): List<DayUi> = (content as? Content.Ready)?.days.orEmpty()

    private companion object {
        val TURBINE_TIMEOUT = 10.seconds
    }
}
