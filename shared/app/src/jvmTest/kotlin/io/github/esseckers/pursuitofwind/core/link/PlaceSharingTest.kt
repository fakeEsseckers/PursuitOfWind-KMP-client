package io.github.esseckers.pursuitofwind.core.link

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.esseckers.pursuitofwind.testing.RecordingShareLauncher
import kotlinx.coroutines.CompletableDeferred
import kotlin.test.Test
import kotlin.test.assertEquals

/** The rule of one share sheet at a time. What the messages say is held by the tests of each screen. */
@OptIn(ExperimentalTestApi::class)
class PlaceSharingTest {
    private val launcher = RecordingShareLauncher()

    private class Screen : LifecycleOwner {
        val registry = LifecycleRegistry.createUnsafe(this)
        override val lifecycle: Lifecycle get() = registry
    }

    @Test
    fun `a second tap while the message is written or its sheet is open shares nothing more`() =
        runComposeUiTest {
            val screen = Screen().apply { registry.currentState = Lifecycle.State.RESUMED }
            lateinit var share: (text: suspend () -> String) -> Unit
            setContent {
                CompositionLocalProvider(LocalLifecycleOwner provides screen) { share = rememberMessageSharer(launcher) }
            }
            val written = CompletableDeferred<String>()

            runOnIdle {
                share { written.await() }
                share { "second" }
            }
            written.complete("first")
            waitForIdle()
            assertEquals(listOf("first"), launcher.shared)

            // The sheet covers the screen.
            runOnIdle {
                screen.registry.currentState = Lifecycle.State.STARTED
                share { "third" }
            }
            waitForIdle()
            assertEquals(listOf("first"), launcher.shared)

            // It is gone, and the next tap shares again.
            runOnIdle {
                screen.registry.currentState = Lifecycle.State.RESUMED
                share { "fourth" }
            }
            waitForIdle()
            assertEquals(listOf("first", "fourth"), launcher.shared)
        }
}
