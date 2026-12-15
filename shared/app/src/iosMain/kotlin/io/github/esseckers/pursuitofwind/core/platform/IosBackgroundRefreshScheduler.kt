package io.github.esseckers.pursuitofwind.core.platform

import co.touchlab.kermit.Logger
import io.github.esseckers.pursuitofwind.app.checkForNewWindows
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.mp.KoinPlatform
import platform.BackgroundTasks.BGAppRefreshTaskRequest
import platform.BackgroundTasks.BGTask
import platform.BackgroundTasks.BGTaskScheduler
import platform.Foundation.NSBundle
import platform.Foundation.NSDate
import platform.Foundation.NSLock
import platform.Foundation.dateWithTimeIntervalSinceNow
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi

/**
 * The hourly check for new session windows on iOS, as a `BGAppRefreshTask`. iOS decides when (and whether) such a task
 * runs: the earliest start the app asks for is an hour away, and the system may run it much later or never, for
 * instance with Background App Refresh off, in Low Power Mode, or after the rider swiped the app away. So this is a
 * best effort, not a schedule.
 *
 * [register] must run before the app finishes launching, on the main thread (`application(_:didFinishLaunching…)`);
 * a second registration of the same identifier would crash, so it is guarded. The task's handler runs on a queue the
 * system picks; the check itself runs on [Dispatchers.Default]. [schedule] and [cancel] may be called from any thread.
 *
 * The system answers "what is waiting?" later and on its own queue, and a run asks for the next one by itself, so a
 * request could be submitted after the rider turned the check off. [cancel] therefore has the last word in a process:
 * nothing is submitted after it until [schedule] is called again, because a submit checks that under the same lock
 * as [cancel]. A process the system starts for a run has not read the rider's choice when the run asks for the next
 * one; the cancel that follows the reading takes that request away.
 */
@OptIn(ExperimentalForeignApi::class, ExperimentalAtomicApi::class)
internal class IosBackgroundRefreshScheduler : BackgroundRefreshScheduler {
    override val available: Boolean = true

    /** Asks for the next run unless one is already waiting, so starting the app does not push the waiting one back. */
    override fun schedule() {
        locked { cancelled = false }
        BGTaskScheduler.sharedScheduler.getPendingTaskRequestsWithCompletionHandler { pending ->
            val waiting = pending.orEmpty().any { (it as? BGAppRefreshTaskRequest)?.identifier == identifier }
            submitUnlessCancelled(waiting)
        }
    }

    override fun cancel() {
        locked {
            cancelled = true
            cancelledSinceSubmit = true
            BGTaskScheduler.sharedScheduler.cancelTaskRequestWithIdentifier(identifier)
        }
    }

    companion object {
        /** The task's identifier: the app's bundle identifier and a suffix; `Info.plist` lists the same one. */
        val identifier: String get() = "${NSBundle.mainBundle.bundleIdentifier ?: "pursuitofwind"}.window-alerts"

        /** The request's earliest start, from now. */
        private const val INTERVAL_SECONDS = 60.0 * 60.0

        private val log = Logger.withTag("BackgroundRefresh")
        private val failures = CoroutineExceptionHandler { _, failure -> log.e(failure) { "The background check failed" } }
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + failures)
        private val lock = NSLock()
        private var registered = false

        /** Read and written under [lock]: whether [cancel] was the last of [schedule] and [cancel] in this process. */
        private var cancelled = false

        /**
         * Read and written under [lock]: whether [cancel] ran since the last request was submitted. The system does
         * not say when it has applied a cancel, so the request it reports as waiting may be the one on its way out.
         */
        private var cancelledSinceSubmit = false

        /** Tells iOS what to run for the task. Safe to call more than once. Main thread, before launch finishes. */
        fun register() {
            if (registered) return
            registered = true
            val accepted =
                BGTaskScheduler.sharedScheduler.registerForTaskWithIdentifier(identifier, usingQueue = null) { task ->
                    if (task != null) run(task)
                }
            if (!accepted) log.w { "The system did not accept the background task; is its identifier in Info.plist?" }
        }

        private inline fun <T> locked(block: () -> T): T {
            lock.lock()
            try {
                return block()
            } finally {
                lock.unlock()
            }
        }

        /**
         * Asks the system for the next run unless the check was cancelled meanwhile. A request reported as [waiting]
         * keeps its time, unless a cancel came since the last submit: then that report cannot be trusted, and the new
         * request replaces whatever is there.
         */
        private fun submitUnlessCancelled(waiting: Boolean = false) {
            locked {
                if (cancelled || (waiting && !cancelledSinceSubmit)) return
                cancelledSinceSubmit = false
                val request = BGAppRefreshTaskRequest(identifier)
                request.earliestBeginDate = NSDate.dateWithTimeIntervalSinceNow(INTERVAL_SECONDS)
                val accepted = BGTaskScheduler.sharedScheduler.submitTaskRequest(request, null)
                if (!accepted) log.w { "The next background check was not scheduled" }
            }
        }

        private fun run(task: BGTask) {
            // The next run is asked for first, so a run that is cut short or fails still leaves the next one waiting.
            // A process the system started for this run has not read the rider's choice yet: if the choice is off,
            // the cancel that follows the reading takes this request away again.
            submitUnlessCancelled()
            val koin = KoinPlatform.getKoinOrNull()
            if (koin == null) {
                task.setTaskCompletedWithSuccess(false)
                return
            }
            // The system takes one answer for a task: the check's own end, or the end of the task's time.
            val answered = AtomicBoolean(false)
            val answer = { success: Boolean ->
                if (answered.compareAndSet(false, true)) task.setTaskCompletedWithSuccess(success)
            }
            var fetched = false
            val job = scope.launch(start = CoroutineStart.LAZY) { fetched = checkForNewWindows(koin) }
            job.invokeOnCompletion { failure -> answer(failure == null && fetched) }
            // When the time is up the system wants its answer at once, not when the cancelled check has unwound;
            // an app that answers late gets less time for its next tasks.
            task.expirationHandler = {
                job.cancel()
                answer(false)
            }
            job.start()
        }
    }
}
