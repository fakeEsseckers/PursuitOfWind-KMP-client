package io.github.esseckers.pursuitofwind.core.platform

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Notification permission on Android. [granted] asks the notification manager, which covers the runtime permission
 * from Android 13 and the app's notification switch on every version, and looks at the channel of the window alerts:
 * a rider can turn off that one category, and Android then drops its notifications without a word. Below Android 13
 * there is no dialog. The dialog needs a visible activity to host it ([PermissionDialog], which also survives the activity
 * being recreated while the dialog is up); with none, the request is refused rather than queued.
 */
internal class AndroidNotificationPermission(
    private val context: Context,
    private val visibleActivity: VisibleActivity,
    private val dialog: PermissionDialog,
) : NotificationPermission {
    /** One caller at a time checks and asks, so a refusal is not followed by the same question from a second caller. */
    private val asking = Mutex()

    override suspend fun granted(): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java)
        // No channel yet means no notification was shown yet; nothing is turned off then.
        val channelOff = manager.getNotificationChannel(AndroidLocalNotifier.CHANNEL_ID)?.importance == NotificationManager.IMPORTANCE_NONE
        return manager.areNotificationsEnabled() && !channelOff
    }

    override suspend fun request(): Boolean =
        asking.withLock {
            // Below Android 13 there is no dialog, so only the rider's own switch in settings can change the answer.
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !granted()) {
                dialog.ask(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
            }
            // The answer is read back from the notification manager, not from the dialog.
            granted()
        }

    override fun openSettings() {
        val intent =
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        val activity = visibleActivity.get()
        if (activity != null) {
            activity.startActivity(intent)
        } else {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
