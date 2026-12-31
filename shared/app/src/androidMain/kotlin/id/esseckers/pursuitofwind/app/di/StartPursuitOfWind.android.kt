package id.esseckers.pursuitofwind.app.di

import android.app.Application
import android.content.Context
import id.esseckers.pursuitofwind.app.language.AndroidAppLocale
import id.esseckers.pursuitofwind.app.language.AppLocale
import id.esseckers.pursuitofwind.core.AppFeatures
import id.esseckers.pursuitofwind.core.map.MapLibreSpotMap
import id.esseckers.pursuitofwind.core.map.SpotMap
import id.esseckers.pursuitofwind.core.platform.AndroidClipboardReader
import id.esseckers.pursuitofwind.core.platform.AndroidLinkLauncher
import id.esseckers.pursuitofwind.core.platform.AndroidLocalNotifier
import id.esseckers.pursuitofwind.core.platform.AndroidLocationPermission
import id.esseckers.pursuitofwind.core.platform.AndroidNotificationPermission
import id.esseckers.pursuitofwind.core.platform.AndroidShareLauncher
import id.esseckers.pursuitofwind.core.platform.BackgroundRefreshScheduler
import id.esseckers.pursuitofwind.core.platform.ClipboardReader
import id.esseckers.pursuitofwind.core.platform.LinkLauncher
import id.esseckers.pursuitofwind.core.platform.LocalNotifier
import id.esseckers.pursuitofwind.core.platform.LocationPermission
import id.esseckers.pursuitofwind.core.platform.NotificationPermission
import id.esseckers.pursuitofwind.core.platform.PermissionDialog
import id.esseckers.pursuitofwind.core.platform.ShareLauncher
import id.esseckers.pursuitofwind.core.platform.VisibleActivity
import id.esseckers.pursuitofwind.core.platform.WorkManagerRefreshScheduler
import id.esseckers.pursuitofwind.data.Environment
import org.koin.dsl.module
import org.maplibre.compose.map.AndroidRenderMode
import org.maplibre.compose.map.MapUiOptions
import kotlin.time.Duration

/**
 * Starts the app's dependency graph. Call from `Application.onCreate`, before any screen is shown. [apiBaseUrl] is the
 * origin of the server the build was made for (`https://api.example.com`); the app always talks to a server, so a
 * blank or malformed address fails the start ([Environment.of]). A debug build passes [windQuestionAfter] to be asked
 * how the wind was that soon after "Route" or "Share"; without it the app asks once the recommended window is over.
 */
fun startPursuitOfWind(
    application: Application,
    apiBaseUrl: String,
    windQuestionAfter: Duration? = null,
) {
    startKoinOnce(
        environment = Environment.of(apiBaseUrl),
        features = AppFeatures(windQuestionAfter = windQuestionAfter),
        platform =
            module {
                single<Context> { application }
                // Created with the graph, before any activity, so it sees the first activity start.
                single(createdAtStart = true) { VisibleActivity(application) }
                single<ShareLauncher> { AndroidShareLauncher(get()) }
                single<ClipboardReader> { AndroidClipboardReader(application) }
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
            },
    )
}
