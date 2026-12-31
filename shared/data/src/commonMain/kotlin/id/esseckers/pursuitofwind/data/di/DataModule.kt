package id.esseckers.pursuitofwind.data.di

import id.esseckers.pursuitofwind.data.Environment
import id.esseckers.pursuitofwind.data.fake.FakePursuitOfWindServer
import id.esseckers.pursuitofwind.data.internal.local.UserCache
import id.esseckers.pursuitofwind.data.internal.network.AuthSession
import id.esseckers.pursuitofwind.data.internal.network.HttpClients
import id.esseckers.pursuitofwind.data.internal.network.PursuitOfWindApi
import id.esseckers.pursuitofwind.data.internal.network.RetryPolicy
import id.esseckers.pursuitofwind.data.repository.AccountRepository
import id.esseckers.pursuitofwind.data.repository.ForecastRepository
import id.esseckers.pursuitofwind.data.repository.PreferencesRepository
import id.esseckers.pursuitofwind.data.repository.ProfileRepository
import id.esseckers.pursuitofwind.data.repository.SpotRepository
import id.esseckers.pursuitofwind.data.repository.WindReportRepository
import id.esseckers.pursuitofwind.data.repository.WindowAlertsRepository
import io.ktor.client.engine.HttpClientEngine
import org.koin.core.module.Module
import org.koin.core.module.dsl.singleOf
import org.koin.dsl.module
import kotlin.time.Clock

/**
 * The data layer for [environment]: repositories backed by a cache of their own (database, settings and secure store
 * named after [Environment.storageName]) and an HTTP client talking to the fake backend or a real server.
 *
 * On Android the graph must also contain the application `Context` (Koin `androidContext`).
 *
 * @param clock time for the fake backend, token expiry and "updated" stamps; tests pass a controllable clock.
 */
fun dataModule(
    environment: Environment,
    clock: Clock = Clock.System,
): Module =
    module {
        includes(platformDataModule(environment.storageName))
        single<Clock> { clock }
        when (environment) {
            Environment.Fake -> {
                single { FakePursuitOfWindServer(get()) }
                single<HttpClientEngine> { get<FakePursuitOfWindServer>().engine }
            }

            is Environment.Remote -> {
                single<HttpClientEngine> { remoteHttpEngine() }
            }
        }
        single {
            HttpClients(
                engine = get(),
                baseUrl = environment.baseUrl(),
                retry = RetryPolicy(),
                session = { get() },
            )
        }
        single {
            val cache = get<UserCache>()
            AuthSession(
                client = { get<HttpClients>().auth },
                store = get(),
                platform = currentPlatform,
                newInstallationId = get(),
                onSignedIn = cache::claimFor,
            )
        }
        single { PursuitOfWindApi(get<HttpClients>().api) }
        singleOf(::UserCache)
        single { AccountRepository(session = get(), api = get(), userCache = get(), clients = get()) }
        singleOf(::ProfileRepository)
        singleOf(::PreferencesRepository)
        singleOf(::SpotRepository)
        singleOf(::ForecastRepository)
        singleOf(::WindowAlertsRepository)
        singleOf(::WindReportRepository)
    }

private fun Environment.baseUrl(): String =
    when (this) {
        Environment.Fake -> FakePursuitOfWindServer.BASE_URL
        is Environment.Remote -> baseUrl
    }
