package io.github.esseckers.pursuitofwind.app

import io.github.esseckers.pursuitofwind.app.di.startKoinOnce
import io.github.esseckers.pursuitofwind.app.language.AppLocale
import io.github.esseckers.pursuitofwind.app.language.IosAppLocale
import io.github.esseckers.pursuitofwind.core.map.MapLibreSpotMap
import io.github.esseckers.pursuitofwind.core.map.SpotMap
import io.github.esseckers.pursuitofwind.core.platform.BackgroundRefreshScheduler
import io.github.esseckers.pursuitofwind.core.platform.IosBackgroundRefreshScheduler
import io.github.esseckers.pursuitofwind.core.platform.IosLinkLauncher
import io.github.esseckers.pursuitofwind.core.platform.IosLocalNotifier
import io.github.esseckers.pursuitofwind.core.platform.IosLocationPermission
import io.github.esseckers.pursuitofwind.core.platform.IosNotificationPermission
import io.github.esseckers.pursuitofwind.core.platform.IosShareLauncher
import io.github.esseckers.pursuitofwind.core.platform.IosTextClipboard
import io.github.esseckers.pursuitofwind.core.platform.LinkLauncher
import io.github.esseckers.pursuitofwind.core.platform.LocalNotifier
import io.github.esseckers.pursuitofwind.core.platform.LocationPermission
import io.github.esseckers.pursuitofwind.core.platform.NoPushToken
import io.github.esseckers.pursuitofwind.core.platform.NotificationPermission
import io.github.esseckers.pursuitofwind.core.platform.PushTokenSource
import io.github.esseckers.pursuitofwind.core.platform.ShareLauncher
import io.github.esseckers.pursuitofwind.core.platform.TextClipboard
import io.github.esseckers.pursuitofwind.core.platform.installNotificationTapDelegate
import io.github.esseckers.pursuitofwind.data.Environment
import org.koin.dsl.module
import platform.Foundation.NSBundle

/**
 * Starts everything the iOS app needs before it shows anything: the dependency graph, the notification delegate and the
 * background task's handler. The app delegate calls this from `application(_:didFinishLaunchingWithOptions:)` on the
 * main thread, which is also where the system starts the process for a background refresh, with no screen.
 * [MainViewController] calls it too; it is safe to call more than once.
 */
fun startPursuitOfWindIos() {
    startKoinOnce(
        // Set per build with API_BASE_URL in Configuration/Config.xcconfig (Config.local.xcconfig). The build stops earlier
        // when it is empty; Environment.of is the backstop and throws at start for a missing or blank address.
        environment = Environment.of(NSBundle.mainBundle.objectForInfoDictionaryKey(API_BASE_URL_KEY) as? String),
        platform =
            module {
                single<ShareLauncher> { IosShareLauncher() }
                single<LinkLauncher> { IosLinkLauncher() }
                single<AppLocale> { IosAppLocale() }
                single<SpotMap> { MapLibreSpotMap() }
                single<TextClipboard> { IosTextClipboard() }
                single<LocationPermission> { IosLocationPermission() }
                single<LocalNotifier> { IosLocalNotifier() }
                single<NotificationPermission> { IosNotificationPermission() }
                single<BackgroundRefreshScheduler> { IosBackgroundRefreshScheduler() }
                single<PushTokenSource> { NoPushToken }
            },
    )
    installNotificationTapDelegate()
    IosBackgroundRefreshScheduler.register()
}

/** The key in `Info.plist` that holds the server's origin for this build. */
private const val API_BASE_URL_KEY = "ApiBaseUrl"
