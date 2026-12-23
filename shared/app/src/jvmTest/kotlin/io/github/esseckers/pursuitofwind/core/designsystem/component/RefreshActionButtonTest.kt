package io.github.esseckers.pursuitofwind.core.designsystem.component

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import io.github.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The button of a notice that refreshes, on the desktop runtime. */
@OptIn(ExperimentalTestApi::class)
class RefreshActionButtonTest {
    private val focus = FocusRequester()
    private var refreshing by mutableStateOf(false)
    private var focused = false
    private var presses = 0

    /** The button alone in a box, which is as large as the room the button takes. */
    private fun ComposeUiTest.show() {
        setContent {
            PursuitOfWindTheme(darkTheme = false) {
                Box(modifier = Modifier.testTag("room")) {
                    RefreshActionButton(
                        text = "Retry",
                        refreshing = refreshing,
                        onClick = { presses++ },
                        modifier = Modifier.focusRequester(focus).onFocusChanged { focused = it.hasFocus }.testTag("button"),
                    )
                }
            }
        }
    }

    @Test
    fun `while a refresh runs the button keeps its room and cannot be found or focused or pressed`() =
        runComposeUiTest {
            show()
            val room = onNodeWithTag("room").getUnclippedBoundsInRoot()
            val button = onNodeWithTag("button").getUnclippedBoundsInRoot()
            onNodeWithTag("button").assertHasClickAction().performClick()
            assertEquals(1, presses)
            runOnIdle { focus.requestFocus() }
            runOnIdle { assertTrue(focused) }

            refreshing = true
            waitForIdle()

            assertEquals(room, onNodeWithTag("room").getUnclippedBoundsInRoot())
            onNodeWithTag("button").assertDoesNotExist()
            onNodeWithText("Retry").assertDoesNotExist()
            // The focus it had is gone, and asking for it again gives it none.
            runOnIdle { assertFalse(focused) }
            runOnIdle { focus.requestFocus() }
            runOnIdle { assertFalse(focused) }
            // The button is all there is in the box, so this is a press on it.
            onNodeWithTag("room").performTouchInput { click() }
            assertEquals(1, presses)

            refreshing = false
            waitForIdle()

            assertEquals(room, onNodeWithTag("room").getUnclippedBoundsInRoot())
            assertEquals(button, onNodeWithTag("button").getUnclippedBoundsInRoot())
            onNodeWithTag("button").performClick()
            assertEquals(2, presses)
            runOnIdle { focus.requestFocus() }
            runOnIdle { assertTrue(focused) }
        }
}
