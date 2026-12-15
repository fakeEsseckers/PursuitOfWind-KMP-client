package io.github.esseckers.pursuitofwind.app.di

import android.app.Application
import android.content.Context
import io.github.esseckers.pursuitofwind.app.language.AndroidAppLocale
import io.github.esseckers.pursuitofwind.app.language.AppLocale
import io.github.esseckers.pursuitofwind.core.map.MapLibreSpotMap
import io.github.esseckers.pursuitofwind.core.map.SpotMap
import io.github.esseckers.pursuitofwind.core.platform.AndroidLinkLauncher
import io.github.esseckers.pursuitofwind.core.platform.AndroidLocalNotifier
import io.github.esseckers.pursuitofwind.core.platform.AndroidLocationPermission
import io.github.esseckers.pursuitofwind.core.platform.AndroidNotificationPermission
import io.github.esseckers.pursuitofwind.core.platform.AndroidShareLauncher
import io.github.esseckers.pursuitofwind.core.platform.AndroidTextClipboard
import io.github.esseckers.pursuitofwind.core.platform.BackgroundRefreshScheduler
import io.github.esseckers.pursuitofwind.core.platform.LinkLauncher
import io.github.esseckers.pursuitofwind.core.platform.LocalNotifier
import io.github.esseckers.pursuitofwind.core.platform.LocationPermission
import io.github.esseckers.pursuitofwind.core.platform.NoPushToken
import io.github.esseckers.pursuitofwind.core.platform.NotificationPermission
import io.github.esseckers.pursuitofwind.core.platform.PermissionDialog
import io.github.esseckers.pursuitofwind.core.platform.PushTokenSource
import io.github.esseckers.pursuitofwind.core.platform.ShareLauncher
import io.github.esseckers.pursuitofwind.core.platform.TextClipboard
import io.github.esseckers.pursuitofwind.core.platform.VisibleActivity
import io.github.esseckers.pursuitofwind.core.platform.WorkManagerRefreshScheduler
import io.github.esseckers.pursuitofwind.data.Environment
import org.koin.dsl.module
import org.maplibre.compose.map.AndroidRenderMode
import org.maplibre.compose.map.MapUiOptions

/**
 * Starts the app's dependency graph. Call from `Application.onCreate`, before any screen is shown. [apiBaseUrl] is the
 * origin of the server the build was made for (`https://api.example.com`); the app always talks to a server, so a
 * blank or malformed address fails the start ([Environment.of]).
 */
fun startPursuitOfWind(
    application: Application,
    apiBaseUrl: String,
) {
    startKoinOnce(
        environment = Environment.of(apiBaseUrl),
        platform =
            module {
                single<Context> { application }
                // Created with the graph, before any activity, so it sees the first activity start.
                single(createdAtStart = true) { VisibleActivity(application) }
                single<ShareLauncher> { AndroidShareLauncher(get()) }
                single<LinkLauncher> { AndroidLinkLauncher(get()) }
                single<LocalNotifier> { AndroidLocalNotifier(application) }
                // One for both permissions, so their system dialogs never overlap.
                single { PermissionDialog(get()) }
                single<NotificationPermission> { AndroidNotificationPermission(application, get(), get()) }
                single<LocationPermission> { AndroidLocationPermission(application, get(), get()) }
                single<BackgroundRefreshScheduler> { WorkManagerRefreshScheduler(application) }
                single<AppLocale> { AndroidAppLocale() }
                single<SpotMap> {
                    // A preview sits inside a scrolling column. The map there draws into a texture, not a surface: a surface is a
                    // hole punched through the window, so it does not follow rounded corners and can lag behind a scroll.
                    MapLibreSpotMap(previewOptions = MapUiOptions(MapUiOptions.None) { renderMode = AndroidRenderMode.Texture })
                }
                single<TextClipboard> { AndroidTextClipboard(application) }
                single<PushTokenSource> { NoPushToken }
            },
    )
}
