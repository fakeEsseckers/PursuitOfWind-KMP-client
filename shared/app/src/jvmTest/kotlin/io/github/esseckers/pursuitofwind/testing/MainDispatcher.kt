package io.github.esseckers.pursuitofwind.testing

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.setMain

/**
 * Ends a test that ran view models on the real data layer, instead of `Dispatchers.resetMain()`.
 *
 * Room and DataStore work on real IO threads. A query that finishes after the test still resumes its cancelled caller
 * through [Dispatchers.Main]. On a device Main always exists and that resume does nothing; reset to "missing" on the
 * JVM, it throws on the IO thread, and kotlinx-coroutines-test fails whichever test starts next. So Main stays a working
 * dispatcher, [Dispatchers.Unconfined], until the next test sets its own.
 */
internal fun releaseMainDispatcher() {
    useMainDispatcher(Dispatchers.Unconfined)
}

/**
 * Makes [dispatcher] the main one, for tests that run on the real data layer.
 *
 * kotlinx-coroutines-test refuses to set Main at the very moment another thread reads it, and such a late resume
 * ([releaseMainDispatcher]) does read it. The read is over at once, so this tries again; a Main that stays in use still
 * fails the test.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun useMainDispatcher(dispatcher: CoroutineDispatcher) {
    repeat(ATTEMPTS) { attempt ->
        try {
            return Dispatchers.setMain(dispatcher)
        } catch (e: IllegalStateException) {
            // The first one says which thread was reading: kept for a test that fails after all.
            if (attempt == 0) e.printStackTrace()
            Thread.sleep(PAUSE_MILLIS)
        }
    }
    Dispatchers.setMain(dispatcher)
}

private const val ATTEMPTS = 20
private const val PAUSE_MILLIS = 5L
