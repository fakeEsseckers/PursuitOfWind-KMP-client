package io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.view

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import io.github.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme
import io.github.esseckers.pursuitofwind.core.ui.Step
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.model.SpotPickerIntent
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.model.SpotPickerState
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.preview.SpotPickerPreviewData
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.viewmodel.SpotPickerReducer
import io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.viewmodel.SpotPickerResult
import io.github.esseckers.pursuitofwind.feature.spotpicker.withAChoice
import io.github.esseckers.pursuitofwind.testing.PHONE_DENSITY
import io.github.esseckers.pursuitofwind.testing.PHONE_SIZE
import io.github.esseckers.pursuitofwind.testing.ScriptedSpotMap
import io.github.esseckers.pursuitofwind.testing.checkTexts
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The spot picker on the desktop runtime: what each state shows, what its rows and buttons send, and how it reads. */
@OptIn(ExperimentalTestApi::class)
class SpotPickerScreenTest {
    private val intents = mutableListOf<SpotPickerIntent>()
    private var backs = 0
    private var maps = 0
    private val map = ScriptedSpotMap()
    private val systemLocale = Locale.getDefault()

    @BeforeTest
    fun english() {
        Locale.setDefault(Locale.ENGLISH)
    }

    @AfterTest
    fun restoreLocale() {
        Locale.setDefault(systemLocale)
    }

    private fun ComposeUiTest.show(
        state: SpotPickerState,
        fontScale: Float = 1f,
        layoutDirection: LayoutDirection = LayoutDirection.Ltr,
    ) {
        setContent {
            CompositionLocalProvider(
                LocalDensity provides Density(LocalDensity.current.density, fontScale),
                LocalLayoutDirection provides layoutDirection,
            ) {
                PursuitOfWindTheme(
                    darkTheme = false,
                ) { SpotPickerScreen(state = state, map = map, onIntent = { intents += it }, onBack = { backs++ }, onOpenMap = { maps++ }) }
            }
        }
    }

    private fun ComposeUiTest.scrollTo(tag: String) {
        onNodeWithTag("spots.list").performScrollToNode(hasTestTag(tag))
    }

    private fun checked(state: ToggleableState) = SemanticsMatcher.expectValue(SemanticsProperties.ToggleableState, state)

    @Test
    fun `each spot is a checkbox with its name and a chosen one shows its drive`() =
        runComposeUiTest {
            show(SpotPickerPreviewData.chosen)

            onNode(isHeading() and hasText("Your spots")).assertIsDisplayed()
            scrollTo("spots.toggle.nordstrand-bay")
            onNodeWithTag("spots.toggle.nordstrand-bay").assert(hasText("Nordstrand Bay")).assert(checked(ToggleableState.On))
            onNodeWithTag("spots.drive.nordstrand-bay").assert(hasAnyDescendant(hasText("2 h")))
            onNodeWithTag("spots.toggle.dune-point").assert(checked(ToggleableState.Off))
            onNodeWithTag("spots.toggle.lake-weiss").assert(hasText("Lake Weiss"))
            onNodeWithTag("spots.done").assert(hasText("Done"))
        }

    @Test
    fun `a row chooses its spot and the drive buttons step it`() =
        runComposeUiTest {
            show(SpotPickerPreviewData.chosen)

            scrollTo("spots.toggle.salt-lagoon")
            onNodeWithTag("spots.toggle.salt-lagoon").performClick()
            scrollTo("spots.drive.nordstrand-bay")
            onNodeWithContentDescription("Longer drive to Nordstrand Bay").performClick()
            onNodeWithContentDescription("Shorter drive to Nordstrand Bay").performClick()
            onNodeWithTag("spots.done").performClick()
            onNodeWithContentDescription("Back").performClick()

            assertEquals(
                listOf(
                    SpotPickerIntent.Toggle(SpotId("salt-lagoon")),
                    SpotPickerIntent.ChangeDrive(SpotId("nordstrand-bay"), Step.UP),
                    SpotPickerIntent.ChangeDrive(SpotId("nordstrand-bay"), Step.DOWN),
                    SpotPickerIntent.Done,
                ),
                intents,
            )
            assertEquals(1, backs)
        }

    @Test
    fun `each spot shows where it is and copies that`() =
        runComposeUiTest {
            show(SpotPickerPreviewData.chosen)

            scrollTo("spots.copy.nordstrand-bay")
            onNodeWithTag("spots.coordinates.nordstrand-bay").assert(hasAnyDescendant(hasText("54.49360, 8.81310")))
            onNodeWithTag(
                "spots.copy.nordstrand-bay",
            ).assert(hasContentDescription("Copy the coordinates of Nordstrand Bay")).performClick()

            assertEquals(listOf<SpotPickerIntent>(SpotPickerIntent.CopyCoordinates(SpotId("nordstrand-bay"))), intents)
        }

    @Test
    fun `with nothing chosen there is no done and no skip`() =
        runComposeUiTest {
            show(SpotPickerPreviewData.fresh)

            onNodeWithTag("spots.done").assertDoesNotExist()
            onNode(hasText("Skip for now")).assertDoesNotExist()
        }

    @Test
    fun `done floats over the list and the last spot scrolls clear of it`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(SpotPickerPreviewData.chosen)

            scrollTo("spots.spot.salt-lagoon")
            waitForIdle()
            val button = onNodeWithTag("spots.done").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val last = onNodeWithTag("spots.spot.salt-lagoon").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val list = onNodeWithTag("spots.list").fetchSemanticsNode().boundsInRoot

            assertTrue(last.bottom <= button.top, "The last spot $last is under the button $button")
            assertTrue(button.bottom <= list.bottom && button.top > list.top, "The button $button floats inside the list $list")
            // Floating: not a bar across the whole screen.
            assertTrue(button.width < list.width / 2, "The button $button spans the list $list")
        }

    @Test
    fun `done is centred where the add button leaves it room and moves aside just enough on a phone`() =
        runSkikoComposeUiTest(size = Size(WIDE_WIDTH, PHONE_SIZE.height), density = PHONE_DENSITY) {
            show(SpotPickerPreviewData.chosen)
            val screen = onRoot().fetchSemanticsNode().boundsInRoot
            val wideDone = onNodeWithTag("spots.done").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val wideAdd = onNodeWithTag("spots.map").assertIsDisplayed().fetchSemanticsNode().boundsInRoot

            assertEquals(screen.center.x, wideDone.center.x, 1f)
            assertTrue(wideDone.right < wideAdd.left && wideAdd.center.x > screen.center.x, "$wideDone and $wideAdd")
            assertEquals(wideDone.bottom, wideAdd.bottom, 0.5f)
        }

    @Test
    fun `on a phone done moves aside as far as the add button reaches into it`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(SpotPickerPreviewData.chosen)
            val screen = onRoot().fetchSemanticsNode().boundsInRoot
            val done = onNodeWithTag("spots.done").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val add = onNodeWithTag("spots.map").assertIsDisplayed().fetchSemanticsNode().boundsInRoot

            // The gap between the two is the one the buttons keep: 8 dp.
            assertEquals(GAP * PHONE_DENSITY.density, add.left - done.right, 1f)
            assertTrue(done.center.x < screen.center.x && done.left >= 0f, "Done $done did not move towards the start of $screen")
            assertTrue(add.right <= screen.right, "The add button $add leaves the screen $screen")
        }

    @Test
    fun `done floats over the map too and the panel under the map stays clear of it`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(SpotPickerPreviewData.onMap.withAChoice())

            val button =
                onNodeWithTag("spots.done")
                    .assertIsDisplayed()
                    .assert(hasText("Done"))
                    .fetchSemanticsNode()
                    .boundsInRoot
            val panel = onNodeWithTag("spots.mapPanel").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            onNodeWithTag("spots.done").performClick()

            assertTrue(panel.bottom <= button.top, "The panel $panel is under the button $button")
            assertEquals(listOf<SpotPickerIntent>(SpotPickerIntent.Done), intents)
        }

    @Test
    fun `on a visit with the spots as they were the list has no done`() =
        runComposeUiTest {
            // Lake Weiss chosen and let go again: Nordstrand Bay is followed as before, and nothing is to be saved.
            show(SpotPickerReducer.reduce(SpotPickerPreviewData.chosen, SpotPickerResult.Toggled(SpotPickerPreviewData.lakeWeiss.id)))

            onNodeWithTag("spots.toggle.nordstrand-bay").assert(checked(ToggleableState.On))
            onNodeWithTag("spots.done").assertDoesNotExist()
            onNodeWithTag("spots.map").assertIsDisplayed()
        }

    @Test
    fun `on a visit with the spots as they were the map has no done though a spot is picked on it`() =
        runComposeUiTest {
            show(SpotPickerPreviewData.onMap)

            onNodeWithTag("spots.mapPanel").assertIsDisplayed()
            onNodeWithTag("spots.done").assertDoesNotExist()
        }

    @Test
    fun `at the end of onboarding the spots that came back with the account are enough for done`() =
        runComposeUiTest {
            val cameBack = SpotPickerPreviewData.mapClear
            show(cameBack.copy(inputs = cameBack.inputs.copy(settingUp = true)))

            onNodeWithTag("spots.done").assertIsDisplayed().performClick()

            assertEquals(listOf<SpotPickerIntent>(SpotPickerIntent.Done), intents)
        }

    @Test
    fun `without a chosen spot the map has no done either`() =
        runComposeUiTest {
            show(SpotPickerPreviewData.onMap.withAChoice().copy(selectedCount = 0))

            onNodeWithTag("spots.done").assertDoesNotExist()
        }

    @Test
    fun `offline the saved list stays with a notice and both retries refresh`() =
        runComposeUiTest {
            show(SpotPickerPreviewData.offline)

            onNodeWithTag("spots.notice").assert(hasText("No connection. Showing the saved list of spots."))
            onNodeWithTag("spots.retry").performClick()
            onNodeWithContentDescription("Refresh").performClick()

            assertEquals(listOf<SpotPickerIntent>(SpotPickerIntent.Refresh, SpotPickerIntent.Refresh), intents)
        }

    @Test
    fun `an error without a saved list offers a retry`() =
        runComposeUiTest {
            show(SpotPickerPreviewData.error)

            onNodeWithTag("spots.error").assert(hasAnyDescendant(hasText("Couldn’t load the spots")))
            onNodeWithTag("spots.retry").performClick()

            assertEquals(listOf<SpotPickerIntent>(SpotPickerIntent.Refresh), intents)
        }

    @Test
    fun `an empty catalog says so`() =
        runComposeUiTest {
            show(SpotPickerPreviewData.empty)

            onNodeWithTag("spots.empty").assert(hasAnyDescendant(hasText("No spots yet")))
            onNodeWithTag("spots.done").assertDoesNotExist()
            onNodeWithTag("spots.emptyMap").assertDoesNotExist()
            onNode(hasTestTag("spots.empty") and hasAnyDescendant(hasText("Tap “Create a new spot”", substring = true))).assertExists()
            onNodeWithTag("spots.map").assert(hasText("Create a new spot")).performClick()

            assertEquals(1, maps)
        }

    @Test
    fun `a spot that is not listed is added on the map`() =
        runComposeUiTest {
            show(SpotPickerPreviewData.chosen)

            onNodeWithTag("spots.map").assert(hasText("Create a new spot")).performClick()

            assertEquals(1, maps)
            assertEquals(emptyList(), intents)
        }

    @Test
    fun `the add button says what it does in every view and is the only thing that does`() =
        runComposeUiTest {
            for (state in listOf(SpotPickerPreviewData.chosen, SpotPickerPreviewData.onMap, SpotPickerPreviewData.fresh)) {
                show(state)
                onNodeWithTag("spots.map").assert(hasText("Create a new spot")).assert(hasClickAction())
                onAllNodes(hasText("Create a new spot")).assertCountEquals(1)
                onNode(hasText("Your spot is not here?", substring = true)).assertDoesNotExist()
            }
        }

    @Test
    fun `a line under the switch says to pick from the spots there are in the list and on the map`() =
        runComposeUiTest {
            show(SpotPickerPreviewData.chosen)
            val listSwitch = onNodeWithTag("spots.view").fetchSemanticsNode().boundsInRoot
            val listLine = onNodeWithTag("spots.choose").assertIsDisplayed().assert(hasText("Pick from the existing spots"))
            assertTrue(listSwitch.bottom <= listLine.fetchSemanticsNode().boundsInRoot.top, "The line is not under the switch")
            // The line took the place of the list's longer introduction.
            onNode(hasText("Pick the spots you ride", substring = true)).assertDoesNotExist()

            show(SpotPickerPreviewData.onMap)
            onNodeWithTag("spots.choose").assertIsDisplayed().assert(hasText("Pick from the existing spots"))

            // Nothing to pick from: no line.
            for (state in listOf(SpotPickerPreviewData.empty, SpotPickerPreviewData.loading, SpotPickerPreviewData.error)) {
                show(state)
                onNodeWithTag("spots.choose").assertDoesNotExist()
            }
        }

    @Test
    fun `the line is as far from the map under it as from the switch and the list starts where it did`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            val gap = 8f * PHONE_DENSITY.density
            show(SpotPickerPreviewData.onMap)
            val switch = onNodeWithTag("spots.view").fetchSemanticsNode().boundsInRoot
            val overMap = onNodeWithTag("spots.choose").fetchSemanticsNode().boundsInRoot
            val shown = onNodeWithTag("map").fetchSemanticsNode().boundsInRoot

            assertEquals(gap, overMap.top - switch.bottom, 0.5f)
            assertEquals(gap, shown.top - overMap.bottom, 0.5f)

            show(SpotPickerPreviewData.chosen)
            val overList = onNodeWithTag("spots.choose").fetchSemanticsNode().boundsInRoot
            val card =
                SemanticsMatcher("a spot's card") {
                    SemanticsProperties.TestTag in it.config && it.config[SemanticsProperties.TestTag].startsWith("spots.spot.")
                }
            val first = onAllNodes(card).fetchSemanticsNodes().minOf { it.boundsInRoot.top }

            assertEquals(overMap, overList)
            assertEquals(2 * gap, first - overList.bottom, 0.5f)
        }

    @Test
    fun `add a spot is as tall as done and on one line with it`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(SpotPickerPreviewData.chosen)

            val add = onNodeWithTag("spots.map").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val done = onNodeWithTag("spots.done").assertIsDisplayed().fetchSemanticsNode().boundsInRoot

            assertEquals(done.height, add.height, 0.5f)
            assertEquals(done.bottom, add.bottom, 0.5f)
            assertEquals(done.top, add.top, 0.5f)
            assertEquals(FAB_HEIGHT * PHONE_DENSITY.density, add.height, 0.5f)
            assertTrue(done.right <= add.left, "The buttons $done and $add are not side by side")
        }

    @Test
    fun `at twice the font size on a phone the add button sits above done and both keep their words whole`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(SpotPickerPreviewData.chosen, fontScale = 2f)

            val screen = onRoot().fetchSemanticsNode().boundsInRoot
            val add = onNodeWithTag("spots.map").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val done = onNodeWithTag("spots.done").assertIsDisplayed().fetchSemanticsNode().boundsInRoot

            assertTrue(add.bottom <= done.top, "The add button $add is not above done $done")
            assertEquals(screen.center.x, done.center.x, 1f)
            assertTrue(add.left >= 0f && add.right <= screen.right, "The add button $add leaves the screen $screen")
            assertEquals(emptySet(), checkTexts().cutOff)
        }

    @Test
    fun `alone each of them is the same height too`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(SpotPickerPreviewData.empty)
            val add = onNodeWithTag("spots.map").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertEquals(FAB_HEIGHT * PHONE_DENSITY.density, add.height, 0.5f)
            val list = onNodeWithTag("spots.empty").fetchSemanticsNode().boundsInRoot
            assertTrue(add.bottom <= list.bottom && add.right <= list.right, "The add button $add is not at the bottom right of $list")

            show(SpotPickerPreviewData.chosen.copy(content = SpotPickerState.Content.Loading))
            onNodeWithTag("spots.map").assertDoesNotExist()
            val done = onNodeWithTag("spots.done").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertEquals(FAB_HEIGHT * PHONE_DENSITY.density, done.height, 0.5f)
        }

    @Test
    fun `there is no add button while loading or after a failed load`() =
        runComposeUiTest {
            show(SpotPickerPreviewData.loading)
            onNodeWithTag("spots.map").assertDoesNotExist()
        }

    @Test
    fun `there is no add button after a failed load either`() =
        runComposeUiTest {
            show(SpotPickerPreviewData.error)

            onNodeWithTag("spots.error").assertExists()
            onNodeWithTag("spots.map").assertDoesNotExist()
        }

    @Test
    fun `in a right to left language the add button is at the left and done beside it`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(SpotPickerPreviewData.chosen, layoutDirection = LayoutDirection.Rtl)

            val add = onNodeWithTag("spots.map").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val done = onNodeWithTag("spots.done").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val list = onNodeWithTag("spots.list").fetchSemanticsNode().boundsInRoot

            // The end of the screen is its left side.
            assertTrue(add.center.x < list.center.x, "The add button $add is not at the end (left) of $list")
            assertTrue(add.right <= done.left, "The add button $add is not before done $done")
            assertEquals(GAP * PHONE_DENSITY.density, done.left - add.right, 1f)
            assertEquals(done.bottom, add.bottom, 0.5f)
        }

    @Test
    fun `the add button floats at the bottom right clear of done and the last spot`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(SpotPickerPreviewData.chosen)

            scrollTo("spots.spot.salt-lagoon")
            waitForIdle()
            val add = onNodeWithTag("spots.map").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val done = onNodeWithTag("spots.done").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val last = onNodeWithTag("spots.spot.salt-lagoon").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val list = onNodeWithTag("spots.list").fetchSemanticsNode().boundsInRoot

            assertTrue(!add.overlaps(done), "The add button $add overlaps done $done")
            assertTrue(last.bottom <= add.top || last.right <= add.left, "The last spot $last is under the add button $add")
            assertTrue(add.center.x > list.center.x && add.right <= list.right, "The add button $add is not at the right of $list")
        }

    @Test
    fun `on a narrow phone at twice the font size the add button sits above done`() =
        runSkikoComposeUiTest(size = Size(NARROW_WIDTH, PHONE_SIZE.height), density = PHONE_DENSITY) {
            show(SpotPickerPreviewData.chosen, fontScale = 2f)

            val add = onNodeWithTag("spots.map").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val done = onNodeWithTag("spots.done").assertIsDisplayed().fetchSemanticsNode().boundsInRoot

            assertTrue(add.bottom <= done.top, "The add button $add is not above done $done")
            // Scrolled to the very end: the four spots are the list's items.
            onNodeWithTag("spots.list").performScrollToIndex(LAST_ITEM)
            waitForIdle()
            val last = onNodeWithTag("spots.spot.salt-lagoon").fetchSemanticsNode().boundsInRoot
            assertTrue(last.bottom <= add.top, "The last spot $last is under the add button $add")
        }

    @Test
    fun `the add button has a russian label`() =
        runComposeUiTest {
            Locale.setDefault(Locale.forLanguageTag("ru"))
            show(SpotPickerPreviewData.empty)

            onNodeWithTag("spots.map").assert(hasText("Создать новый спот"))
            onNode(hasTestTag("spots.empty") and hasAnyDescendant(hasText("Нажми «Создать новый спот»", substring = true))).assertExists()
        }

    @Test
    fun `a failed save says why above the button`() =
        runComposeUiTest {
            show(SpotPickerPreviewData.saveFailed)

            onNodeWithTag("spots.saveError").assert(hasText("The server is having trouble. Try again in a few minutes."))
        }

    @Test
    fun `loading is announced to screen readers`() =
        runComposeUiTest {
            show(SpotPickerPreviewData.loading)

            onNode(hasTestTag("spots.loading") and hasContentDescription("Loading the spots")).assertExists()
        }

    @Test
    fun `russian speakers get the picker in russian`() =
        runComposeUiTest {
            Locale.setDefault(Locale.forLanguageTag("ru"))
            show(SpotPickerPreviewData.chosen)

            onNode(isHeading() and hasText("Твои споты")).assertIsDisplayed()
            onNodeWithTag("spots.choose").assert(hasText("Выбери споты из существующих"))
            scrollTo("spots.drive.nordstrand-bay")
            onNodeWithTag("spots.drive.nordstrand-bay").assert(hasAnyDescendant(hasText("2 ч")))
            onNodeWithTag("spots.copy.nordstrand-bay").assert(hasContentDescription("Скопировать координаты: Nordstrand Bay"))
            onNodeWithTag("spots.done").assert(hasText("Готово"))
        }

    @Test
    fun `no text is cut off at twice the font size on a phone`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(SpotPickerPreviewData.chosen, fontScale = 2f)

            val checked = mutableSetOf<String>()
            val cutOff = mutableSetOf<String>()
            // The list only lays out what is on screen, so bring each row in before measuring its text.
            listOf("dune-point", "lake-weiss", "nordstrand-bay", "salt-lagoon").forEach { id ->
                scrollTo("spots.spot.$id")
                val fit = checkTexts()
                checked += fit.checked
                cutOff += fit.cutOff
            }

            assertTrue("Salt Lagoon" in checked, "The last row was never measured: $checked")
            assertEquals(emptySet(), cutOff)
        }

    private companion object {
        /** Pixels: narrower than a phone, so that "Done" at twice the font size leaves no room beside it. */
        const val NARROW_WIDTH = 540f

        /** Pixels: a tablet, where "Done" at the centre and the add button at the end do not meet. */
        const val WIDE_WIDTH = 2400f
        const val LAST_ITEM = 3

        /** The room the floating buttons keep between them, in dp. */
        const val GAP = 8f

        /** The height of a regular floating action button, in dp. */
        const val FAB_HEIGHT = 56f
    }
}
