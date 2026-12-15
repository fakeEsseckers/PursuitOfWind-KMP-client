package io.github.esseckers.pursuitofwind.core.map

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import io.github.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Sizes
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Spacing
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * The map's controls on their own, in a box of a given height at one pixel per dp: which of them the room holds and
 * where the column stands, with nothing covered and with a part of the box covered at the top or the bottom. What is
 * covered can change while the controls are on screen ([cover]), as when a panel appears over a map.
 */
@OptIn(ExperimentalTestApi::class)
class MapControlsTest {
    private val column = Sizes.touchTarget * 3 + Sizes.border + Spacing.s
    private val enough = column + Sizes.mapOrnamentClearance * 2
    private var myLocation = 0
    private val zoom = MapZoom()
    private var covered by mutableStateOf(PaddingValues())

    private fun ComposeUiTest.show(
        height: Dp,
        covered: PaddingValues = PaddingValues(),
        direction: LayoutDirection = LayoutDirection.Ltr,
    ) {
        this@MapControlsTest.covered = covered
        setContent {
            PursuitOfWindTheme(darkTheme = false) {
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    Box(modifier = Modifier.width(240.dp).height(height)) {
                        MapControls(
                            zoom = zoom,
                            onMyLocation = { myLocation++ },
                            covered = this@MapControlsTest.covered,
                            tagPrefix = "m",
                        )
                    }
                }
            }
        }
    }

    /** The screen covers another part of the map that is already shown. */
    private fun ComposeUiTest.cover(covered: PaddingValues) {
        this@MapControlsTest.covered = covered
        waitForIdle()
    }

    private fun ComposeUiTest.top(tag: String): Float = onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.top

    private fun ComposeUiTest.bottom(tag: String): Float = onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot.bottom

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
            // With nothing covered the column is at the middle of the box.
            assertEquals((enough.value - column.value) / 2f, top("m.zoomIn"), 0.5f)
            assertEquals((enough.value + column.value) / 2f, bottom("m.myLocation"), 0.5f)
        }

    @Test
    fun `one dp short of that only my location stays, at the middle of the box`() =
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
    fun `in a very short box my location is still a 48 dp square, at the middle`() =
        runComposeUiTest {
            show(30.dp)

            assertTrue(!zoomShown())
            val place = onNodeWithTag("m.myLocation").fetchSemanticsNode().boundsInRoot
            assertEquals(48f, place.width, 0.5f)
            assertEquals(48f, place.height, 0.5f)
            assertEquals(15f, place.center.y, 0.5f)
        }

    @Test
    fun `what the screen covers is taken off before the rule applies, and my location stays at the middle of the box`() =
        runComposeUiTest {
            show(enough + 40.dp, covered = PaddingValues(bottom = 41.dp))

            assertTrue(!zoomShown())
            val place = onNodeWithTag("m.myLocation").fetchSemanticsNode().boundsInRoot
            // The free part is one dp short, but the covered part is far from the button: it is where it was.
            assertEquals((enough.value + 40f) / 2f, place.center.y, 0.5f)
        }

    @Test
    fun `covered room at the bottom that does not reach the column leaves it where it was with nothing covered`() =
        runComposeUiTest {
            val height = 400.dp
            show(height)
            val before = top("m.zoomIn")

            cover(PaddingValues(bottom = 60.dp))

            assertTrue(zoomShown())
            assertEquals((height.value - column.value) / 2f, before, 0.5f)
            assertEquals(before, top("m.zoomIn"), 0.5f)
        }

    @Test
    fun `covered room at the bottom grows and the column stays until it reaches it, then is pushed to the clearance above it`() =
        runComposeUiTest {
            val height = 400.dp
            val middle = (height.value - column.value) / 2f
            // Exactly as much room as the column and the clearance need below the middle: still not moved.
            show(height, covered = PaddingValues(bottom = height - Sizes.mapOrnamentClearance - column - middle.dp))
            assertEquals(middle, top("m.zoomIn"), 0.5f)

            // 100 dp covered is 32.5 dp more than that: the column is pushed up by as much, to the clearance above it.
            cover(PaddingValues(bottom = 100.dp))
            assertTrue(zoomShown())
            assertEquals(height.value - 100f - Sizes.mapOrnamentClearance.value, bottom("m.myLocation"), 0.5f)
        }

    @Test
    fun `covered room at the top that does not reach the column leaves it where it was`() =
        runComposeUiTest {
            val height = 400.dp
            show(height, covered = PaddingValues(top = 50.dp))

            assertTrue(zoomShown())
            assertEquals((height.value - column.value) / 2f, top("m.zoomIn"), 0.5f)
        }

    @Test
    fun `covered room at the top that reaches the column pushes it to the clearance below it`() =
        runComposeUiTest {
            // The middle of a 500 dp box puts the column's top at 173.5 dp, inside the 200 dp covered at the top.
            show(500.dp, covered = PaddingValues(top = 200.dp))

            assertTrue(zoomShown())
            assertEquals(200f + Sizes.mapOrnamentClearance.value, top("m.zoomIn"), 0.5f)
        }

    @Test
    fun `covered room that leaves exactly enough keeps all three, clear of it by the clearance`() =
        runComposeUiTest {
            show(enough + 40.dp, covered = PaddingValues(bottom = 40.dp))

            assertTrue(zoomShown())
            assertEquals(enough.value - Sizes.mapOrnamentClearance.value, bottom("m.myLocation"), 0.5f)
            onNodeWithTag("m.zoomIn").performClick()
            onNodeWithTag("m.zoomOut").performClick()
        }

    @Test
    fun `my location alone follows the same rule, unmoved until a covered part reaches it`() =
        runComposeUiTest {
            show(200.dp, covered = PaddingValues(bottom = 10.dp))
            assertTrue(!zoomShown())
            assertEquals(76f, top("m.myLocation"), 0.5f)

            cover(PaddingValues(bottom = 30.dp))
            assertEquals(200f - 30f - Sizes.mapOrnamentClearance.value, bottom("m.myLocation"), 0.5f)

            cover(PaddingValues(top = 30.dp))
            assertEquals(30f + Sizes.mapOrnamentClearance.value, top("m.myLocation"), 0.5f)
        }

    @Test
    fun `where the free part holds exactly the button and the clearances my location is at the clearance, as on both sides of it`() =
        runComposeUiTest {
            // Free part 160 dp = 48 + 2 * 56: the range of the first rule has shrunk to one place.
            show(200.dp, covered = PaddingValues(bottom = 40.dp))
            assertTrue(!zoomShown())
            assertEquals(Sizes.mapOrnamentClearance.value, top("m.myLocation"), 0.5f)

            // Two dp less: the middle of the free part, one dp away, not a jump.
            cover(PaddingValues(bottom = 42.dp))
            assertEquals(Sizes.mapOrnamentClearance.value - 1f, top("m.myLocation"), 0.5f)
        }

    @Test
    fun `where the free part cannot hold my location with the clearances it is centred in the free part`() =
        runComposeUiTest {
            show(200.dp, covered = PaddingValues(top = 80.dp, bottom = 20.dp))

            assertTrue(!zoomShown())
            val place = onNodeWithTag("m.myLocation").fetchSemanticsNode().boundsInRoot
            assertEquals(48f, place.height, 0.5f)
            assertEquals(80f + (100f - 48f) / 2f, place.top, 0.5f)
        }

    @Test
    fun `where the free part is shorter than the button it is still a 48 dp square, centred in the free part`() =
        runComposeUiTest {
            show(200.dp, covered = PaddingValues(bottom = 180.dp))

            val place = onNodeWithTag("m.myLocation").fetchSemanticsNode().boundsInRoot
            assertEquals(48f, place.width, 0.5f)
            assertEquals(48f, place.height, 0.5f)
            assertEquals(10f, place.center.y, 0.5f)
        }

    @Test
    fun `from right to left the column is at the left edge, past what is covered at that side`() =
        runComposeUiTest {
            show(enough, covered = PaddingValues(end = 20.dp), direction = LayoutDirection.Rtl)

            assertTrue(zoomShown())
            val place = onNodeWithTag("m.myLocation").fetchSemanticsNode().boundsInRoot
            assertEquals(20f + Spacing.s.value, place.left, 0.5f)
            assertEquals((enough.value + column.value) / 2f, place.bottom, 0.5f)
        }

    @Test
    fun `what is covered at the end moves the column in from the end edge`() =
        runComposeUiTest {
            show(enough, covered = PaddingValues(start = 30.dp, end = 20.dp))

            val place = onNodeWithTag("m.myLocation").fetchSemanticsNode().boundsInRoot
            assertEquals(240f - 20f - Spacing.s.value, place.right, 0.5f)
        }

    @Test
    fun `the place is continuous as a covered part grows, past every change of rule and past the whole box`() {
        val clearance = Sizes.mapOrnamentClearance
        for ((box, height) in listOf(200 to Sizes.touchTarget, 400 to column)) {
            for (grown in 0..box + 50) {
                val bottomNow = controlsTop(box.dp, 0.dp, grown.dp, height, clearance).value
                val bottomNext = controlsTop(box.dp, 0.dp, (grown + 1).dp, height, clearance).value
                assertTrue(abs(bottomNext - bottomNow) <= 1f, "jump from $bottomNow to $bottomNext at $grown dp at the bottom")
                val topNow = controlsTop(box.dp, grown.dp, 0.dp, height, clearance).value
                val topNext = controlsTop(box.dp, (grown + 1).dp, 0.dp, height, clearance).value
                assertTrue(abs(topNext - topNow) <= 1f, "jump from $topNow to $topNext at $grown dp at the top")
            }
        }
    }

    @Test
    fun `a box covered by more than its height keeps the button where the covered parts meet`() {
        val button = Sizes.touchTarget
        val clearance = Sizes.mapOrnamentClearance
        // Covered whole from the bottom: the free part is the top edge, and the button is centred on it.
        assertEquals(-24f, controlsTop(200.dp, 0.dp, 200.dp, button, clearance).value)
        assertEquals(-24f, controlsTop(200.dp, 0.dp, 300.dp, button, clearance).value)
        // Covered whole from the top: the free part is the bottom edge.
        assertEquals(176f, controlsTop(200.dp, 260.dp, 0.dp, button, clearance).value)
        // Both: they meet where the top one ends.
        assertEquals(46f, controlsTop(200.dp, 70.dp, 160.dp, button, clearance).value)
    }
}
