package id.esseckers.pursuitofwind.app.di

import co.touchlab.kermit.Logger
import id.esseckers.pursuitofwind.app.EarlyLink
import id.esseckers.pursuitofwind.app.navigation.PendingLinks
import id.esseckers.pursuitofwind.core.AppFeatures
import id.esseckers.pursuitofwind.core.location.di.myLocationModule
import id.esseckers.pursuitofwind.data.Environment
import id.esseckers.pursuitofwind.data.di.dataModule
import id.esseckers.pursuitofwind.feature.alerts.di.alertsModule
import id.esseckers.pursuitofwind.feature.alerts.presentation.AlertsSchedule
import id.esseckers.pursuitofwind.feature.profile.di.profileModule
import id.esseckers.pursuitofwind.feature.spotdetail.di.spotDetailModule
import id.esseckers.pursuitofwind.feature.spotmap.di.spotMapModule
import id.esseckers.pursuitofwind.feature.spots.di.spotsModule
import id.esseckers.pursuitofwind.feature.spots.domain.repository.SpotsRepository
import id.esseckers.pursuitofwind.feature.today.di.todayModule
import id.esseckers.pursuitofwind.feature.windquestion.di.windQuestionModule
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import org.koin.core.Koin
import org.koin.core.context.startKoin
import org.koin.core.module.Module
import org.koin.dsl.module
import org.koin.mp.KoinPlatform
import kotlin.time.Clock

/**
 * The whole graph for [environment], apart from platform objects such as the Android `Context`. [riderZone] is where
 * the rider is, read each time a screen is created; tests pin it, so they do not depend on the machine's zone.
 * [features] says which parts of the app are switched on; what is off in the app is listed in [AppFeatures].
 */
internal fun appModules(
    environment: Environment,
    clock: Clock = Clock.System,
    riderZone: () -> TimeZone = TimeZone::currentSystemDefault,
    features: AppFeatures = AppFeatures(),
): List<Module> =
    listOf(
        module {
            factory<TimeZone> { riderZone() }
            single { features }
            single { PendingLinks() }
        },
        dataModule(environment, clock),
        myLocationModule,
        todayModule,
        spotDetailModule,
        profileModule,
        spotMapModule,
        spotsModule,
        alertsModule,
        windQuestionModule,
    )

/**
 * Starts Koin once per process with [platform] bindings, in [environment]: the real server the build was given the
 * base URL of ([Environment.of]); the in-app fake backend is for tests. [features] are the parts of the app that are on
 * in this build. From here on the
 * platform's background check follows the rider's choice ([AlertsSchedule]), also when the system started the process
 * without a screen, and the spots are kept at hand for the Spots tab ([SpotsRepository.latest]).
 */
internal fun startKoinOnce(
    platform: Module,
    environment: Environment,
    features: AppFeatures = AppFeatures(),
) {
    if (KoinPlatform.getKoinOrNull() != null) return
    val koin = startKoin { modules(listOf(platform) + appModules(environment, features = features)) }.koin
    EarlyLink.take()?.let { koin.get<PendingLinks>().open(it) }
    // Lives as long as the process. A failure here is logged, not thrown: it must not take the app down with it.
    val failures = CoroutineExceptionHandler { _, failure -> Logger.withTag("App").e(failure) { "Work started with the app failed" } }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + failures)
    koin.followStorage(scope)
}

/** What follows the phone's storage in [scope] for as long as the app runs, whatever is on screen. */
internal fun Koin.followStorage(scope: CoroutineScope) {
    scope.launch { get<AlertsSchedule>().follow() }
    scope.launch { get<SpotsRepository>().follow() }
}
