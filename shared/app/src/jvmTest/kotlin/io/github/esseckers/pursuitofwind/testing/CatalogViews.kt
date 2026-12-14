package io.github.esseckers.pursuitofwind.testing

import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick

/**
 * Brings the list of a catalog screen that opens on the map on screen: waits for its switch, presses "List" unless the
 * list shows already, and waits for the list. [prefix] is `spots` (the spot picker) or `myspots` (the Spots tab).
 */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.showList(
    prefix: String,
    timeoutMillis: Long = 10_000L,
) {
    waitUntil(timeoutMillis = timeoutMillis) { onAllNodes(hasTestTag("$prefix.view.LIST")).fetchSemanticsNodes().isNotEmpty() }
    if (onAllNodes(hasTestTag("$prefix.list")).fetchSemanticsNodes().isEmpty()) onNodeWithTag("$prefix.view.LIST").performClick()
    waitUntil(timeoutMillis = timeoutMillis) { onAllNodes(hasTestTag("$prefix.list")).fetchSemanticsNodes().isNotEmpty() }
}
