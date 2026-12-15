package io.github.esseckers.pursuitofwind.core.platform

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import co.touchlab.kermit.Logger

/**
 * Opens a link with [Intent.ACTION_VIEW], with no chooser and no package named: Android picks the app that handles
 * the link (Google Maps when it is installed and enabled, otherwise a browser). It starts from the app's [VisibleActivity];
 * with none visible the app is in the background, where Android may block the start without a word, so nothing is opened.
 */
internal class AndroidLinkLauncher(
    private val visibleActivity: VisibleActivity,
) : LinkLauncher {
    override fun open(url: String): Boolean {
        val activity = visibleActivity.get()
        if (activity == null) {
            Logger.withTag("LinkLauncher").w { "No activity is visible, so the link was not opened" }
            return false
        }
        return try {
            activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            true
        } catch (_: ActivityNotFoundException) {
            Logger.withTag("LinkLauncher").w { "No app can open the link" }
            false
        } catch (_: SecurityException) {
            // The app the system picked refuses the start (not exported, or a device policy).
            Logger.withTag("LinkLauncher").w { "The app that handles the link refused it" }
            false
        }
    }
}
