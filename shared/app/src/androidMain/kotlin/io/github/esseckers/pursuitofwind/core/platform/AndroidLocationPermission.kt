package io.github.esseckers.pursuitofwind.core.platform

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Location permission on Android: the precise and the approximate permission are asked for together, and either one
 * is enough to show the rider on the map (from Android 12 the rider may grant only the approximate one). The dialog
 * needs a visible activity to host it ([PermissionDialog], which also survives the activity being recreated); with
 * none, the request is refused rather than queued.
 */
internal class AndroidLocationPermission(
    private val context: Context,
    private val visibleActivity: VisibleActivity,
    private val dialog: PermissionDialog,
) : LocationPermission {
    /** One caller at a time checks and asks, so a refusal is not followed by the same question from a second caller. */
    private val asking = Mutex()

    override suspend fun granted(): Boolean =
        POSITION_PERMISSIONS.any {
            context.checkSelfPermission(it) ==
                PackageManager.PERMISSION_GRANTED
        }

    override suspend fun request(): Boolean =
        asking.withLock {
            if (!granted()) dialog.ask(POSITION_PERMISSIONS)
            granted()
        }

    override fun openSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
        val activity = visibleActivity.get()
        if (activity != null) {
            activity.startActivity(intent)
        } else {
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    private companion object {
        val POSITION_PERMISSIONS = arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
    }
}
