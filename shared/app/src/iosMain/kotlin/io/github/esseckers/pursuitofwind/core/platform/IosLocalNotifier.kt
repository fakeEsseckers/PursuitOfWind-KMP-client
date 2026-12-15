package io.github.esseckers.pursuitofwind.core.platform

import kotlinx.coroutines.suspendCancellableCoroutine
import platform.UserNotifications.UNMutableNotificationContent
import platform.UserNotifications.UNNotificationRequest
import platform.UserNotifications.UNNotificationSound
import platform.UserNotifications.UNUserNotificationCenter
import kotlin.coroutines.resume

/**
 * Local notifications through `UNUserNotificationCenter`. The notification's id is the request's identifier, so a new
 * request with the same id replaces the one that is still in the notification area. A request without a trigger is
 * delivered at once. The link goes into `userInfo`, where [NotificationTapDelegate] reads it on a tap. Without the
 * rider's permission the system drops the request, which is what the interface promises, so nothing is checked here.
 * May run on any thread: `UNUserNotificationCenter` is thread-safe and answers on its own queue.
 */
internal class IosLocalNotifier : LocalNotifier {
    override suspend fun show(notification: LocalNotification) {
        val content =
            UNMutableNotificationContent().apply {
                setTitle(notification.title)
                setBody(notification.text)
                setSound(UNNotificationSound.defaultSound)
                notification.link?.let { setUserInfo(mapOf(LINK_KEY to it)) }
            }
        val request = UNNotificationRequest.requestWithIdentifier(notification.id, content, trigger = null)
        suspendCancellableCoroutine { continuation ->
            // A failure (for instance no permission) is not the caller's to handle: nothing shows and nothing fails.
            UNUserNotificationCenter.currentNotificationCenter().addNotificationRequest(request) { continuation.resume(Unit) }
        }
    }

    internal companion object {
        /** The key in a notification's `userInfo` that holds the link a tap opens. */
        const val LINK_KEY = "link"
    }
}
