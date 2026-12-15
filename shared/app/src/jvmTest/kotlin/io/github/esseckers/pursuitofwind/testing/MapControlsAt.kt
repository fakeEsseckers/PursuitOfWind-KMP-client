package io.github.esseckers.pursuitofwind.testing

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import io.github.esseckers.pursuitofwind.core.map.MapZoom
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Where the app's own map controls are, as the screen laid them out. */
internal class MapControlsAt(
    val zoomIn: Rect,
    val zoomOut: Rect,
    val myLocation: Rect,
) {
    /** The column they form, from the top of "zoom in" to the bottom of "My location". */
    val column: Rect = Rect(zoomIn.left, zoomIn.top, myLocation.right, myLocation.bottom)
}

/** The three controls of a map whose tags start with [prefix]; each must be on screen. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.mapControls(prefix: String): MapControlsAt =
    MapControlsAt(
        zoomIn = onNodeWithTag("$prefix.zoomIn").assertIsDisplayed().fetchSemanticsNode().boundsInRoot,
        zoomOut = onNodeWithTag("$prefix.zoomOut").assertIsDisplayed().fetchSemanticsNode().boundsInRoot,
        myLocation = onNodeWithTag("$prefix.myLocation").assertIsDisplayed().fetchSemanticsNode().boundsInRoot,
    )

/**
 * The controls read as one column at the end of the map: each at least 48 dp ([density] px per dp) both ways, "zoom in"
 * over "zoom out" over "My location" with a common left edge, at the end edge of the [map] and centred in what the
 * screen leaves uncovered ([coveredBottomPx] of the map's bottom is covered).
 */
internal fun MapControlsAt.assertColumnOn(
    map: Rect,
    coveredBottomPx: Float,
    density: Float,
) {
    val least = 48f * density - 0.5f
    for ((name, bounds) in listOf("zoomIn" to zoomIn, "zoomOut" to zoomOut, "myLocation" to myLocation)) {
        assertTrue(bounds.width >= least && bounds.height >= least, "$name $bounds is under 48 dp")
    }
    assertTrue(zoomIn.bottom <= zoomOut.top + 1f, "zoomIn $zoomIn is not over zoomOut $zoomOut")
    assertTrue(zoomOut.bottom <= myLocation.top, "My location $myLocation is not under zoomOut $zoomOut")
    assertEquals(zoomIn.left, zoomOut.left, 1f)
    assertEquals(zoomIn.left, myLocation.left, 1f)
    assertTrue(column.right <= map.right && column.right > map.right - map.width / 4, "column $column is not at the end of $map")
    val uncovered = (map.top + map.bottom - coveredBottomPx) / 2f
    assertEquals(uncovered, column.center.y, 1f, "column $column is not centred in the uncovered part of $map")
}

/** Presses "zoom in", "zoom out" and "zoom in" again on the screen under [prefix] and checks the map was asked for them. */
@OptIn(ExperimentalTestApi::class)
internal fun ComposeUiTest.assertZoomButtonsAskTheMap(
    prefix: String,
    map: ScriptedSpotMap,
) {
    onNodeWithTag("$prefix.zoomIn").performClick()
    onNodeWithTag("$prefix.zoomOut").performClick()
    onNodeWithTag("$prefix.zoomIn").performClick()
    waitForIdle()
    assertEquals(listOf(MapZoom.IN, MapZoom.OUT, MapZoom.IN), map.zoomSteps)
}
