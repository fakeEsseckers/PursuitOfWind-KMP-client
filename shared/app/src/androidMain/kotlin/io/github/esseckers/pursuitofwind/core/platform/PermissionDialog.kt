package io.github.esseckers.pursuitofwind.core.platform

import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.time.Duration.Companion.seconds

/**
 * The system's permission dialog, as a question that ends: [ask] returns when the rider answered, or when the question
 * is over for good (no activity, the activity went away, no new one came). The answer is not read here: callers read it
 * back from the system.
 *
 * A rotation or a dark-mode switch recreates the activity while the dialog is up. The result is then handed to the new
 * activity's registry, so the question keeps one key, random per question (a stale result left by a dead process never
 * matches it), and registers it again on the activity that replaces the old one, as `rememberLauncherForActivityResult`
 * does. Only the first activity launches the dialog. Everything runs on the main thread.
 *
 * One instance serves every permission of the app, and it shows one dialog at a time: the system answers a request made
 * while another dialog is up at once, with nothing granted, which a caller would take for a refusal.
 */
internal class PermissionDialog(
    private val visibleActivity: VisibleActivity,
) {
    private val showing = Mutex()

    suspend fun ask(permissions: Array<String>) {
        showing.withLock { show(permissions) }
    }

    private suspend fun show(permissions: Array<String>) {
        withContext(Dispatchers.Main.immediate) {
            var host = visibleActivity.get() as? ComponentActivity ?: return@withContext
            val key = "permission-dialog-${UUID.randomUUID()}"
            var launch = true
            while (true) {
                var launcher: ActivityResultLauncher<Array<String>>? = null
                try {
                    val ended = wait(host, key, permissions, launch) { launcher = it }
                    if (ended != Ended.RECREATED) return@withContext
                } finally {
                    launcher?.unregister()
                }
                // The old activity is gone: the answer comes to whichever replaces it, if one does soon.
                host = visibleActivity.awaitStartedOtherThan(host, NEW_ACTIVITY_WAIT) as? ComponentActivity ?: return@withContext
                launch = false
            }
        }
    }

    private enum class Ended { ANSWERED, RECREATED, GONE }

    /** Registers [key] on [host], launches the dialog if [launch], and waits for the answer or for [host] to be destroyed. */
    private suspend fun wait(
        host: ComponentActivity,
        key: String,
        permissions: Array<String>,
        launch: Boolean,
        onLauncher: (ActivityResultLauncher<Array<String>>) -> Unit,
    ): Ended {
        var destroyed: LifecycleEventObserver? = null
        try {
            return suspendCancellableCoroutine { continuation ->
                val launcher =
                    host.activityResultRegistry.register(key, ActivityResultContracts.RequestMultiplePermissions()) {
                        if (continuation.isActive) continuation.resume(Ended.ANSWERED)
                    }
                onLauncher(launcher)
                val observer =
                    LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_DESTROY && continuation.isActive) {
                            continuation.resume(if (host.isChangingConfigurations) Ended.RECREATED else Ended.GONE)
                        }
                    }
                destroyed = observer
                host.lifecycle.addObserver(observer)
                if (launch) launcher.launch(permissions)
            }
        } finally {
            // However the wait ended, the activity does not keep an observer of a question that is over.
            destroyed?.let(host.lifecycle::removeObserver)
        }
    }

    private companion object {
        /** How long a question waits for the activity that replaces a recreated one. */
        val NEW_ACTIVITY_WAIT = 5.seconds
    }
}
