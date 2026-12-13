package io.github.esseckers.pursuitofwind.core.platform

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import platform.CoreLocation.CLAuthorizationStatus
import platform.CoreLocation.CLLocationManager
import platform.CoreLocation.CLLocationManagerDelegateProtocol
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedAlways
import platform.CoreLocation.kCLAuthorizationStatusAuthorizedWhenInUse
import platform.CoreLocation.kCLAuthorizationStatusNotDetermined
import platform.Foundation.NSURL
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationOpenSettingsURLString
import platform.darwin.NSObject
import kotlin.coroutines.resume

/**
 * Location permission on iOS: `CLLocationManager.requestWhenInUseAuthorization` and its delegate. The system shows its
 * dialog only while the status is "not determined"; after that the rider changes it in the app's settings. Create it on
 * the main thread (Koin does, with the graph): the manager reports to the run loop of the thread that made it.
 */
@OptIn(ExperimentalForeignApi::class)
internal class IosLocationPermission : LocationPermission {
    private val manager = CLLocationManager()

    /** One question at a time. */
    private val asking = Mutex()
    private var waiting: ((Unit) -> Unit)? = null

    /** The manager keeps its delegate weakly, so this class holds it. */
    private val delegate =
        object : NSObject(), CLLocationManagerDelegateProtocol {
            override fun locationManagerDidChangeAuthorization(manager: CLLocationManager) {
                // The manager also reports the status it starts with, which is still "not determined": not an answer.
                if (manager.authorizationStatus != kCLAuthorizationStatusNotDetermined) {
                    waiting?.invoke(Unit)
                    waiting = null
                }
            }
        }

    init {
        manager.delegate = delegate
    }

    override suspend fun granted(): Boolean = manager.authorizationStatus.allowsPosition()

    override suspend fun request(): Boolean =
        asking.withLock {
            if (manager.authorizationStatus == kCLAuthorizationStatusNotDetermined) {
                suspendCancellableCoroutine<Unit> { continuation ->
                    waiting = { continuation.resume(Unit) }
                    continuation.invokeOnCancellation { waiting = null }
                    manager.requestWhenInUseAuthorization()
                }
            }
            granted()
        }

    override fun openSettings() {
        val url = NSURL.URLWithString(UIApplicationOpenSettingsURLString) ?: return
        UIApplication.sharedApplication.openURL(url, options = emptyMap<Any?, Any?>(), completionHandler = null)
    }

    private fun CLAuthorizationStatus.allowsPosition(): Boolean =
        this == kCLAuthorizationStatusAuthorizedWhenInUse || this == kCLAuthorizationStatusAuthorizedAlways
}
