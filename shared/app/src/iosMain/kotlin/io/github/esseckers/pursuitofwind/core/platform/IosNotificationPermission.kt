package io.github.esseckers.pursuitofwind.core.platform

import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenNotificationSettingsURLString
import platform.UserNotifications.UNAuthorizationOptionAlert
import platform.UserNotifications.UNAuthorizationOptionSound
import platform.UserNotifications.UNAuthorizationStatusAuthorized
import platform.UserNotifications.UNAuthorizationStatusEphemeral
import platform.UserNotifications.UNAuthorizationStatusProvisional
import platform.UserNotifications.UNNotificationSetting
import platform.UserNotifications.UNNotificationSettingDisabled
import platform.UserNotifications.UNUserNotificationCenter
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.coroutines.resume

/**
 * Notification permission on iOS. The system shows its dialog once, while the status is "not determined"; after a
 * refusal `requestAuthorization` answers false without a dialog, and the rider changes it in the app's settings.
 * [granted] reads the settings the system holds: the app's switch, and the alert switch of its notifications, which
 * a rider can turn off on its own. The calls to the notification center may come from any thread; the settings page
 * is opened on the main thread.
 */
internal class IosNotificationPermission : NotificationPermission {
    /** One caller at a time checks and asks, so a refusal is not followed by the same question from a second caller. */
    private val asking = Mutex()

    override suspend fun granted(): Boolean =
        suspendCancellableCoroutine { continuation ->
            UNUserNotificationCenter.currentNotificationCenter().getNotificationSettingsWithCompletionHandler { settings ->
                val allowed =
                    settings != null &&
                        settings.authorizationStatus in SHOWING &&
                        settings.alertSetting != UNNotificationSettingDisabled
                continuation.resume(allowed)
            }
        }

    override suspend fun request(): Boolean =
        asking.withLock {
            suspendCancellableCoroutine<Unit> { continuation ->
                UNUserNotificationCenter.currentNotificationCenter().requestAuthorizationWithOptions(
                    UNAuthorizationOptionAlert or UNAuthorizationOptionSound,
                ) { _, _ -> continuation.resume(Unit) }
            }
            // The answer is read back from the settings, not from the dialog's result.
            granted()
        }

    override fun openSettings() {
        // The page of this app's notifications in the system's settings, not the app's page one level above it.
        val url = NSURL.URLWithString(UIApplicationOpenNotificationSettingsURLString) ?: return
        dispatch_async(dispatch_get_main_queue()) {
            UIApplication.sharedApplication.openURL(url, options = emptyMap<Any?, Any?>(), completionHandler = null)
        }
    }

    private companion object {
        val SHOWING = setOf(UNAuthorizationStatusAuthorized, UNAuthorizationStatusProvisional, UNAuthorizationStatusEphemeral)
    }
}
