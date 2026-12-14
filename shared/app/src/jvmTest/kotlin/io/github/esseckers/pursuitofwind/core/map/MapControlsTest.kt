package io.github.esseckers.pursuitofwind.core.map

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Sizes
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Spacing
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The map's controls on their own, in a box of a given height at one pixel per dp: which of them the room holds. */
@OptIn(ExperimentalTestApi::class)
class MapControlsTest {
    private val column = Sizes.touchTarget * 3 + Sizes.border + Spacing.s
    private val enough = column + Sizes.mapOrnamentClearance * 2
    private var myLocation = 0
    private val zoom = MapZoom()

    private fun ComposeUiTest.show(
        height: Dp,
        covered: PaddingValues = PaddingValues(),
    ) {
        setContent {
            PursuitOfWindTheme(darkTheme = false) {
                Box(modifier = Modifier.width(240.dp).height(height)) {
                    MapControls(zoom = zoom, onMyLocation = { myLocation++ }, covered = covered, tagPrefix = "m")
                }
            }
        }
    }

    private fun ComposeUiTest.zoomShown(): Boolean =
        onAllNodesWithTag("m.zoomIn").fetchSemanticsNodes().isNotEmpty() &&
            onAllNodesWithTag("m.zoomOut").fetchSemanticsNodes().isNotEmpty()

    @Test
    fun `with room for the column and the ornaments above and below it all three controls are there`() =
        runComposeUiTest {
            show(enough)

            assertTrue(zoomShown())
            onNodeWithTag("m.myLocation").assertIsDisplayed()
            // The gap to the end edge is the library's 8 dp.
            val place = onNodeWithTag("m.myLocation").fetchSemanticsNode().boundsInRoot
            assertEquals(240f - Spacing.s.value, place.right, 0.5f)
        }

    @Test
    fun `one dp short of that only my location stays, centred`() =
        runComposeUiTest {
            show(enough - 1.dp)

            assertTrue(!zoomShown())
            val place = onNodeWithTag("m.myLocation").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertEquals(48f, place.width, 0.5f)
            assertEquals(48f, place.height, 0.5f)
            assertEquals((enough.value - 1f) / 2f, place.center.y, 0.5f)
            onNodeWithTag("m.myLocation").performClick()
            assertEquals(1, myLocation)
        }

    @Test
    fun `in a very short free part my location is still a 48 dp square, centred`() =
        runComposeUiTest {
            show(30.dp)

            assertTrue(!zoomShown())
            val place = onNodeWithTag("m.myLocation").fetchSemanticsNode().boundsInRoot
            assertEquals(48f, place.width, 0.5f)
            assertEquals(48f, place.height, 0.5f)
            assertEquals(15f, place.center.y, 0.5f)
        }

    @Test
    fun `what the screen covers is taken off before the rule applies`() =
        runComposeUiTest {
            show(enough + 40.dp, covered = PaddingValues(bottom = 41.dp))

            assertTrue(!zoomShown())
            val place = onNodeWithTag("m.myLocation").fetchSemanticsNode().boundsInRoot
            // Centred in what is left above the covered part.
            assertEquals((enough.value - 1f) / 2f, place.center.y, 0.5f)
        }

    @Test
    fun `covered room that still leaves enough keeps all three, centred above it`() =
        runComposeUiTest {
            show(enough + 40.dp, covered = PaddingValues(bottom = 40.dp))

            assertTrue(zoomShown())
            val top = onNodeWithTag("m.zoomIn").fetchSemanticsNode().boundsInRoot
            val bottom = onNodeWithTag("m.myLocation").fetchSemanticsNode().boundsInRoot
            assertEquals(enough.value / 2f, (top.top + bottom.bottom) / 2f, 0.5f)
            onNodeWithTag("m.zoomIn").performClick()
            onNodeWithTag("m.zoomOut").performClick()
        }
}
