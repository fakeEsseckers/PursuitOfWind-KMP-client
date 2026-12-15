package io.github.esseckers.pursuitofwind.core.platform

import io.github.esseckers.pursuitofwind.app.openLink
import platform.UserNotifications.UNNotification
import platform.UserNotifications.UNNotificationPresentationOptionBanner
import platform.UserNotifications.UNNotificationPresentationOptionList
import platform.UserNotifications.UNNotificationPresentationOptionSound
import platform.UserNotifications.UNNotificationPresentationOptions
import platform.UserNotifications.UNNotificationResponse
import platform.UserNotifications.UNUserNotificationCenter
import platform.UserNotifications.UNUserNotificationCenterDelegateProtocol
import platform.darwin.NSObject

/**
 * What the app does with its notifications while the system is showing them. A tap opens the notification's link
 * ([openLink] keeps a link that arrives before the graph is up). A notification that arrives while the app is in front
 * is shown as a banner too, with its sound, as Android shows it: iOS would otherwise drop it, and a rider looking at
 * the app is as much in need of a new window as one who is not. The center calls this on the main thread.
 */
internal object NotificationTapDelegate : NSObject(), UNUserNotificationCenterDelegateProtocol {
    /** Makes this the center's delegate. The center keeps its delegate weakly; this object lives as long as the process. */
    fun install() {
        UNUserNotificationCenter.currentNotificationCenter().delegate = this
    }

    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        willPresentNotification: UNNotification,
        withCompletionHandler: (UNNotificationPresentationOptions) -> Unit,
    ) {
        withCompletionHandler(
            UNNotificationPresentationOptionBanner or UNNotificationPresentationOptionList or UNNotificationPresentationOptionSound,
        )
    }

    override fun userNotificationCenter(
        center: UNUserNotificationCenter,
        didReceiveNotificationResponse: UNNotificationResponse,
        withCompletionHandler: () -> Unit,
    ) {
        linkOf(didReceiveNotificationResponse.notification.request.content.userInfo)?.let { openLink(it) }
        withCompletionHandler()
    }
}

/** The link in a notification's `userInfo`, null when there is none or it is not text. */
internal fun linkOf(userInfo: Map<Any?, *>): String? = userInfo[IosLocalNotifier.LINK_KEY] as? String
