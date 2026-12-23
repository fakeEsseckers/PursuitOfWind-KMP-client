package io.github.esseckers.pursuitofwind.feature.today.presentation.view

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import io.github.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Sizes
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Spacing
import io.github.esseckers.pursuitofwind.core.ui.TimeRange
import io.github.esseckers.pursuitofwind.engine.model.Reason
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.today.at
import io.github.esseckers.pursuitofwind.feature.today.day
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.SpotChipUi
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.TodayIntent
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.TodayState
import io.github.esseckers.pursuitofwind.feature.today.presentation.preview.TodayPreviewData
import io.github.esseckers.pursuitofwind.feature.today.ride
import kotlinx.datetime.LocalDate
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The Today screen on the desktop runtime: what each state shows, what its buttons send, and how it reads. */
@OptIn(ExperimentalTestApi::class)
class TodayScreenTest {
    private val intents = mutableListOf<TodayIntent>()
    private val systemLocale = Locale.getDefault()

    /** Today's sample with two more windows on Saturday's card: the longest line they can give a GO card. */
    private val readyWithMoreWindows =
        TodayState(
            TodayState.Content.Ready(
                listOf(
                    TodayPreviewData.gustyToday,
                    TodayPreviewData.tooShortTomorrow,
                    TodayPreviewData.saturdayOn.copy(moreWindows = listOf(TimeRange("09:00", "11:00"), TimeRange("18:00", "20:00"))),
                ),
            ),
        )

    @BeforeTest
    fun english() {
        Locale.setDefault(Locale.ENGLISH)
    }

    @AfterTest
    fun restoreLocale() {
        Locale.setDefault(systemLocale)
    }

    private fun ComposeUiTest.show(
        state: TodayState,
        fontScale: Float = 1f,
    ) {
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                PursuitOfWindTheme(darkTheme = false) { TodayScreen(state = state, onIntent = { intents += it }) }
            }
        }
    }

    private fun ComposeUiTest.scrollTo(tag: String) {
        onNodeWithTag("today.days").performScrollToNode(hasTestTag(tag))
    }

    /** Every text on the three day cards fits its box and the screen; [lastText] proves the last card was measured. */
    private fun ComposeUiTest.assertNothingCutOff(lastText: String) {
        val screenWidth = onRoot().fetchSemanticsNode().size.width
        val checked = mutableSetOf<String>()
        val cutOff = mutableSetOf<String>()
        // The list only lays out what is on screen, so bring each card in before measuring its text.
        listOf("today.day.2026-10-22", "today.day.2026-10-23", "today.day.2026-10-24").forEach { card ->
            onNodeWithTag("today.days").performScrollToNode(hasTestTag(card))
            onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
                .fetchSemanticsNodes()
                .forEach { node ->
                    val text =
                        node.config
                            .getOrNull(SemanticsProperties.Text)
                            ?.joinToString()
                            .orEmpty()
                    val layouts = mutableListOf<TextLayoutResult>()
                    node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
                    checked += text
                    // Clipped vertically by its own box, or pushed past the edge of the screen.
                    if (layouts.any { it.didOverflowHeight } || node.boundsInRoot.left < 0f || node.boundsInRoot.right > screenWidth) {
                        cutOff += text
                    }
                }
        }

        assertTrue(lastText in checked, "The last card was never measured: $checked")
        assertEquals(emptySet(), cutOff)
    }

    @Test
    fun `a GO day reads as one card with the spot and window and kite and departure and the ride`() =
        runComposeUiTest {
            show(TodayPreviewData.ready)
            scrollTo("today.day.2026-10-24")

            onNodeWithTag("today.day.2026-10-24")
                .assertIsDisplayed()
                .assert(hasText("GO"))
                .assert(hasText("Saturday"))
                .assert(hasText("Nordstrand Bay"))
                .assert(hasText("13:00–17:00"))
                .assert(hasText("18–22 kn"))
                .assert(hasText("Kite 9 m²"))
                .assert(hasText("Leave by 10:30"))
                .assert(hasText("High confidence"))
                .assert(hasText("Andrei drives, leaves at 08:30"))
                .assert(hasText("2 seats free"))
            // The other spots are chips of their own with the name only, so screen readers reach them after the card.
            onNodeWithTag("today.alternative.2026-10-24.lake-weiss").assert(hasText("Lake Weiss")).assert(hasText("14:00").not())
            onNodeWithTag("today.alternative.2026-10-24.salt-lagoon").assert(hasText("Salt Lagoon"))
        }

    @Test
    fun `a GO card opens its spot on that day and a chip opens its own spot and not the card`() =
        runComposeUiTest {
            show(TodayPreviewData.ready)
            scrollTo("today.day.2026-10-24")

            onNodeWithTag("today.day.2026-10-24").assert(hasClickAction())
            // Where the card has no chip or button of its own: its top edge, inside the padding.
            onNodeWithTag("today.day.2026-10-24").performTouchInput { click(Offset(width / 2f, 1f)) }
            onNodeWithTag("today.alternative.2026-10-24.lake-weiss").performClick()

            assertEquals(
                listOf<TodayIntent>(
                    TodayIntent.OpenSpot(SpotId("nordstrand-bay"), LocalDate(2026, 10, 24)),
                    TodayIntent.OpenSpot(SpotId("lake-weiss"), LocalDate(2026, 10, 24)),
                ),
                intents,
            )
        }

    @Test
    fun `a GO card has a Route button that sends the spot's place and does not open the spot`() =
        runSkikoComposeUiTest(size = Size(PHONE_WIDTH_PX, PHONE_HEIGHT_PX), density = Density(PHONE_DENSITY)) {
            show(TodayPreviewData.ready)
            scrollTo("today.route.2026-10-24")

            onNodeWithTag("today.route.2026-10-24")
                .assertIsDisplayed()
                .assert(hasText("Route"))
                .assert(hasContentDescription("Show the route to Nordstrand Bay in maps"))
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
                .performClick()

            assertEquals(listOf<TodayIntent>(TodayIntent.OpenRoute(TodayPreviewData.nordstrandBay)), intents)
            val button = onNodeWithTag("today.route.2026-10-24").getUnclippedBoundsInRoot()
            assertTrue(button.height >= Sizes.touchTarget && button.width >= Sizes.touchTarget, "$button")
            // The last thing on the card: under the confidence chip, the other spots and the rides.
            val chip = onNodeWithText("High confidence", useUnmergedTree = true).getUnclippedBoundsInRoot()
            val spot = onNodeWithTag("today.alternative.2026-10-24.salt-lagoon").getUnclippedBoundsInRoot()
            val ride = onNodeWithTag("today.ride.rid_7f3c", useUnmergedTree = true).getUnclippedBoundsInRoot()
            val divider = onNodeWithTag("today.divider.2026-10-24", useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertTrue(
                chip.bottom <= spot.top && spot.bottom <= divider.top && divider.bottom <= ride.top && ride.bottom <= button.top,
                "$chip $spot $divider $ride $button",
            )
        }

    @Test
    fun `without a crew the divider stands between the chips and Route and a card without chips has none`() =
        runComposeUiTest {
            val alone = TodayPreviewData.saturdayOn.copy(rides = emptyList(), hasCrew = false, offer = null)
            val plain = alone.copy(date = LocalDate(2026, 10, 25), alternatives = emptyList())
            show(TodayState(TodayState.Content.Ready(listOf(alone, plain))))

            scrollTo("today.route.2026-10-24")
            val spot = onNodeWithTag("today.alternative.2026-10-24.salt-lagoon").getUnclippedBoundsInRoot()
            val divider = onNodeWithTag("today.divider.2026-10-24", useUnmergedTree = true).getUnclippedBoundsInRoot()
            val button = onNodeWithTag("today.route.2026-10-24").getUnclippedBoundsInRoot()
            assertTrue(spot.bottom <= divider.top && divider.bottom <= button.top, "$spot $divider $button")

            scrollTo("today.route.2026-10-25")
            onNodeWithTag("today.route.2026-10-25").assertIsDisplayed()
            onNodeWithTag("today.divider.2026-10-25", useUnmergedTree = true).assertDoesNotExist()
        }

    @Test
    fun `a GO card names the other windows of the day at its spot under the best one and has no such line without them`() =
        runComposeUiTest {
            val twice = TodayPreviewData.saturdayOn.copy(moreWindows = listOf(TimeRange("09:00", "11:00")))
            val thrice =
                twice.copy(date = LocalDate(2026, 10, 25), moreWindows = listOf(TimeRange("09:00", "11:00"), TimeRange("18:00", "20:00")))
            val once = TodayPreviewData.saturdayOn.copy(date = LocalDate(2026, 10, 26))
            show(TodayState(TodayState.Content.Ready(listOf(twice, thrice, once))))

            // Part of the card, so a screen reader reads it with the answer.
            onNodeWithTag("today.day.2026-10-24").assert(hasText("Another window: 09:00–11:00"))
            val best = onAllNodesWithText("13:00–17:00", useUnmergedTree = true).onFirst().getUnclippedBoundsInRoot()
            val more = onNodeWithTag("today.more_windows.2026-10-24", useUnmergedTree = true).getUnclippedBoundsInRoot()
            assertTrue(best.bottom <= more.top, "$best $more")

            scrollTo("today.day.2026-10-25")
            onNodeWithTag("today.day.2026-10-25").assert(hasText("More windows: 09:00–11:00, 18:00–20:00"))
            scrollTo("today.day.2026-10-26")
            onNodeWithTag("today.more_windows.2026-10-26", useUnmergedTree = true).assertDoesNotExist()
        }

    @Test
    fun `the other windows of a GO day read in russian`() =
        runComposeUiTest {
            Locale.setDefault(Locale.forLanguageTag("ru"))
            val twice = TodayPreviewData.saturdayOn.copy(moreWindows = listOf(TimeRange("09:00", "11:00")))
            val thrice =
                twice.copy(date = LocalDate(2026, 10, 25), moreWindows = listOf(TimeRange("09:00", "11:00"), TimeRange("18:00", "20:00")))
            show(TodayState(TodayState.Content.Ready(listOf(twice, thrice))))

            onNodeWithTag("today.day.2026-10-24").assert(hasText("Ещё окно: 09:00–11:00"))
            scrollTo("today.day.2026-10-25")
            onNodeWithTag("today.day.2026-10-25").assert(hasText("Ещё окна: 09:00–11:00, 18:00–20:00"))
        }

    @Test
    fun `the other windows of a GO day are not cut off at twice the font size on a phone`() =
        runSkikoComposeUiTest(size = Size(PHONE_WIDTH_PX, PHONE_HEIGHT_PX), density = Density(PHONE_DENSITY)) {
            show(readyWithMoreWindows, fontScale = 2f)

            assertNothingCutOff(lastText = "More windows: 09:00–11:00, 18:00–20:00")
        }

    @Test
    fun `the other windows of a GO day are not cut off at twice the font size in russian either`() =
        runSkikoComposeUiTest(size = Size(PHONE_WIDTH_PX, PHONE_HEIGHT_PX), density = Density(PHONE_DENSITY)) {
            Locale.setDefault(Locale.forLanguageTag("ru"))
            show(readyWithMoreWindows, fontScale = 2f)

            assertNothingCutOff(lastText = "Ещё окна: 09:00–11:00, 18:00–20:00")
        }

    @Test
    fun `only a GO card has a Route button, and each GO day has its own`() =
        runComposeUiTest {
            val second = TodayPreviewData.modelsDisagree.copy(date = LocalDate(2026, 10, 25), alternatives = emptyList(), offer = null)
            show(TodayState(TodayState.Content.Ready(listOf(TodayPreviewData.gustyToday, TodayPreviewData.saturdayOn, second))))

            onNodeWithTag("today.route.2026-10-22").assertDoesNotExist()
            scrollTo("today.route.2026-10-25")
            onNodeWithTag("today.route.2026-10-25").performClick()
            scrollTo("today.route.2026-10-24")
            onNodeWithTag("today.route.2026-10-24").performClick()

            assertEquals(
                listOf<TodayIntent>(
                    TodayIntent.OpenRoute(second.location),
                    TodayIntent.OpenRoute(TodayPreviewData.nordstrandBay),
                ),
                intents,
            )
        }

    @Test
    fun `I'm going on a GO card offers the crew a ride for that window`() =
        runComposeUiTest {
            show(TodayPreviewData.ready)
            scrollTo("today.offer.2026-10-24")

            onNodeWithTag("today.offer.2026-10-24")
                .assert(hasText("I’m going"))
                .assert(hasContentDescription("I’m going to Nordstrand Bay: offer your crew a ride"))
                .performClick()

            assertEquals(listOf<TodayIntent>(TodayIntent.OfferRide(assertNotNull(TodayPreviewData.saturdayOn.offer))), intents)
        }

    @Test
    fun `a NO-GO card with several spots opens each spot from its chip and with one spot as a whole`() =
        runComposeUiTest {
            show(TodayPreviewData.ready)

            onNodeWithTag("today.day.2026-10-22").assert(hasClickAction().not())
            onNodeWithTag("today.spot.2026-10-22.nordstrand-bay").performClick()
            onNodeWithTag("today.day.2026-10-23").performClick()

            assertEquals(
                listOf<TodayIntent>(
                    TodayIntent.OpenSpot(SpotId("nordstrand-bay"), LocalDate(2026, 10, 22)),
                    TodayIntent.OpenSpot(SpotId("nordstrand-bay"), LocalDate(2026, 10, 23)),
                ),
                intents,
            )
        }

    @Test
    fun `a NO-GO day gives the main reason and the next good day and its spots show only their names`() =
        runComposeUiTest {
            show(TodayPreviewData.ready)

            onNodeWithTag("today.day.2026-10-22")
                .assert(hasText("NO-GO"))
                .assert(hasText("Today"))
                .assert(hasText("Too gusty"))
                .assert(hasText("Next good day: Saturday"))
            onNodeWithTag("today.spot.2026-10-22.lake-weiss").assert(hasText("Lake Weiss")).assert(hasText("Too gusty").not())
            onNodeWithTag(
                "today.spot.2026-10-22.nordstrand-bay",
            ).assert(hasText("Nordstrand Bay")).assert(hasText("Offshore", substring = true).not())
        }

    @Test
    fun `a day whose wind is good only outside the riding hours says so`() =
        runComposeUiTest {
            val outside = TodayPreviewData.tooShortTomorrow.copy(reason = Reason.OUTSIDE_RIDING_HOURS)
            show(TodayPreviewData.ready.copy(content = TodayState.Content.Ready(listOf(outside))))

            onNodeWithTag("today.day.2026-10-23").assert(hasText("Wind only outside your riding hours"))
        }

    @Test
    fun `a day with no daylight left says it is too late today and the forecast has none yet for another date`() =
        runComposeUiTest {
            val today = TodayPreviewData.gustyToday.copy(reason = Reason.DARK)
            val later = TodayPreviewData.tooShortTomorrow.copy(reason = Reason.DARK)
            show(TodayPreviewData.ready.copy(content = TodayState.Content.Ready(listOf(today, later))))

            onNodeWithTag("today.day.2026-10-22").assert(hasText("Too late today: no daylight left"))
            onNodeWithTag("today.day.2026-10-23").assert(hasText("The forecast has no daylight hours yet"))
        }

    @Test
    fun `a rider who rents reads a reason about kites as one about the sizes there are to rent`() =
        runComposeUiTest {
            val own = TodayPreviewData.gustyToday.copy(reason = Reason.UNDERPOWERED_FOR_QUIVER)
            val rented = TodayPreviewData.tooShortTomorrow.copy(reason = Reason.OVERPOWERED_FOR_QUIVER, rentalKites = true)
            show(TodayPreviewData.ready.copy(content = TodayState.Content.Ready(listOf(own, rented))))

            onNodeWithTag("today.day.2026-10-22").assert(hasText("Your kites are too small"))
            onNodeWithTag("today.day.2026-10-23").assert(hasText("Too strong even for the smallest kite"))
        }

    @Test
    fun `a day with no daylight left says so in russian`() =
        runComposeUiTest {
            Locale.setDefault(Locale.forLanguageTag("ru"))
            val today = TodayPreviewData.gustyToday.copy(reason = Reason.DARK)
            val later = TodayPreviewData.tooShortTomorrow.copy(reason = Reason.DARK)
            show(TodayPreviewData.ready.copy(content = TodayState.Content.Ready(listOf(today, later))))

            onNodeWithTag("today.day.2026-10-22").assert(hasText("Сегодня уже поздно: светлого времени не осталось"))
            onNodeWithTag("today.day.2026-10-23").assert(hasText("В прогнозе пока нет светлых часов"))
        }

    @Test
    fun `the header names the screen and says how old the forecast is`() =
        runComposeUiTest {
            show(TodayPreviewData.ready)

            onNode(isHeading() and hasText("Go?")).assertIsDisplayed()
            onNodeWithTag("today.header").assert(hasText("Updated 12 min ago"))
        }

    @Test
    fun `the disclaimer follows the answers and ends with the credit to the forecast's source, which asks to open its site`() =
        runComposeUiTest {
            show(TodayPreviewData.ready)

            scrollTo("forecast.source")
            onNodeWithText("is not safety advice", substring = true).assertIsDisplayed()
            onNodeWithTag("forecast.source")
                .assertIsDisplayed()
                .assert(hasText("Weather data by Open-Meteo.com"))
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
                .performClick()

            assertEquals(listOf<TodayIntent>(TodayIntent.OpenForecastSource), intents)
            // One small line, as tall as a touch target.
            val credit = onNodeWithTag("forecast.source").getUnclippedBoundsInRoot()
            assertTrue(credit.height >= Sizes.touchTarget, "$credit")
        }

    @Test
    fun `the credit to the forecast's source reads in russian`() =
        runComposeUiTest {
            Locale.setDefault(Locale.forLanguageTag("ru"))
            show(TodayPreviewData.ready)

            scrollTo("forecast.source")
            onNodeWithTag("forecast.source").assertIsDisplayed().assert(hasText("Данные о погоде: Open-Meteo.com"))
        }

    @Test
    fun `offline the cached answers stay with a notice and a retry button`() =
        runComposeUiTest {
            show(TodayPreviewData.offline)

            onNodeWithTag("today.notice").assert(hasText("No connection. Showing the last saved forecast."))
            onNodeWithTag("today.header").assert(hasText("Updated 5 h ago"))
            onNodeWithTag("today.retry").performClick()

            assertEquals(listOf<TodayIntent>(TodayIntent.Refresh), intents)
        }

    @Test
    fun `while the retry runs the notice stays where it is and has no button`() =
        runComposeUiTest {
            var state by mutableStateOf(TodayPreviewData.offline)
            setContent { PursuitOfWindTheme(darkTheme = false) { TodayScreen(state = state, onIntent = { intents += it }) } }
            val notice = onNodeWithTag("today.notice").getUnclippedBoundsInRoot()
            val button = onNodeWithTag("today.retry").getUnclippedBoundsInRoot()
            val press: TouchInjectionScope.() -> Unit = {
                click(Offset(((button.left + button.right) / 2).toPx(), ((button.top + button.bottom) / 2).toPx()))
            }
            onRoot().performTouchInput(press)
            assertEquals(listOf<TodayIntent>(TodayIntent.Refresh), intents)

            state = TodayPreviewData.offline.copy(isRefreshing = true)
            waitForIdle()

            onNodeWithTag("today.notice").assert(hasText("No connection. Showing the last saved forecast."))
            assertEquals(notice, onNodeWithTag("today.notice").getUnclippedBoundsInRoot())
            onNodeWithTag("today.retry").assertDoesNotExist()
            onNodeWithText("Retry").assertDoesNotExist()
            // A press where the button was starts nothing more.
            onRoot().performTouchInput(press)
            assertEquals(listOf<TodayIntent>(TodayIntent.Refresh), intents)

            // The retry failed too: the same notice, and its button is back where it was.
            state = TodayPreviewData.offline
            waitForIdle()

            assertEquals(notice, onNodeWithTag("today.notice").getUnclippedBoundsInRoot())
            assertEquals(button, onNodeWithTag("today.retry").getUnclippedBoundsInRoot())
            onNodeWithTag("today.retry").performClick()
            assertEquals(listOf<TodayIntent>(TodayIntent.Refresh, TodayIntent.Refresh), intents)
        }

    @Test
    fun `the notice about the crew's rides keeps its place and loses its button while a refresh runs`() =
        runComposeUiTest {
            var state by mutableStateOf(TodayPreviewData.ready.copy(crewFailed = true))
            setContent { PursuitOfWindTheme(darkTheme = false) { TodayScreen(state = state, onIntent = { intents += it }) } }
            val notice = onNodeWithTag("today.notice").getUnclippedBoundsInRoot()
            onNodeWithTag("today.notice").assert(hasText("Couldn’t update your crew’s rides."))
            onNodeWithTag("today.retry").assert(hasText("Retry")).performClick()
            assertEquals(listOf<TodayIntent>(TodayIntent.Refresh), intents)

            state = state.copy(isRefreshing = true)
            waitForIdle()

            onNodeWithTag("today.notice").assert(hasText("Couldn’t update your crew’s rides."))
            assertEquals(notice, onNodeWithTag("today.notice").getUnclippedBoundsInRoot())
            onNodeWithTag("today.retry").assertDoesNotExist()
            onNodeWithText("Retry").assertDoesNotExist()
        }

    @Test
    fun `an error without cached data offers a retry`() =
        runComposeUiTest {
            show(TodayPreviewData.error)

            onNodeWithText("Couldn’t load the forecast").assertIsDisplayed()
            onNodeWithText("No connection. Check your internet and try again.").assertIsDisplayed()
            onNodeWithTag("today.retry").performClick()

            assertEquals(listOf<TodayIntent>(TodayIntent.Refresh), intents)
        }

    @Test
    fun `a new rider is asked for a profile and a rider without favorites for spots with a button to each`() =
        runComposeUiTest {
            var state by mutableStateOf(TodayPreviewData.noProfile)
            setContent { PursuitOfWindTheme(darkTheme = false) { TodayScreen(state = state, onIntent = { intents += it }) } }

            onNodeWithText("Tell us about you").assertIsDisplayed()
            onNodeWithTag("today.setUpProfile").assert(hasText("Set up your profile")).performClick()
            state = TodayPreviewData.noSpots
            onNodeWithText("Pick your spots").assertIsDisplayed()
            onNodeWithTag("today.pickSpots").assert(hasText("Pick spots")).performClick()

            assertEquals(listOf(TodayIntent.SetUpProfile, TodayIntent.PickSpots), intents)
        }

    @Test
    fun `loading is announced to screen readers`() =
        runComposeUiTest {
            show(TodayPreviewData.loading)

            onNode(hasTestTag("today.loading") and hasContentDescription("Loading the forecast")).assertExists()
        }

    @Test
    fun `screen readers get a refresh action on the title and on every day instead of the pull gesture`() =
        runComposeUiTest {
            show(TodayPreviewData.ready)

            fun refreshOn(tag: String) =
                onNodeWithTag(tag)
                    .fetchSemanticsNode()
                    .config[SemanticsActions.CustomActions]
                    .single { it.label == "Refresh" }

            refreshOn("today.header")
            refreshOn("today.day.2026-10-23")
            val onToday = refreshOn("today.day.2026-10-22")
            runOnIdle { onToday.action() }

            assertEquals(listOf<TodayIntent>(TodayIntent.Refresh), intents)
        }

    @Test
    fun `days and the title are headings so screen readers can jump between them`() =
        runComposeUiTest {
            show(TodayPreviewData.ready)

            onNodeWithTag("today.header").assert(isHeading())
            onNodeWithTag("today.day.2026-10-22").assert(isHeading())
        }

    @Test
    fun `the spots of a NO-GO card are chips that are buttons and the next good day is a regular hint`() =
        runComposeUiTest {
            show(TodayPreviewData.ready)

            val chips = listOf("lake-weiss", "nordstrand-bay").map { onNodeWithTag("today.spot.2026-10-22.$it") }
            chips.forEach { chip ->
                chip.assert(hasClickAction()).assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
                assertTrue(chip.getUnclippedBoundsInRoot().let { it.bottom - it.top } >= Sizes.touchTarget)
            }
            val (first, second) = chips.map { it.getUnclippedBoundsInRoot() }
            assertTrue(second.left >= first.right + Spacing.s || second.top >= first.bottom, "The chips touch: $first $second")

            fun styleOf(matcher: SemanticsMatcher): TextStyle {
                val layouts = mutableListOf<TextLayoutResult>()
                onNode(
                    matcher and SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult),
                    useUnmergedTree = true,
                ).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
                return layouts.single().layoutInput.style
            }
            val chip = styleOf(hasText("Lake Weiss") and hasAnyAncestor(hasTestTag("today.spot.2026-10-22.lake-weiss")))
            val hint = styleOf(hasText("Next good day: Saturday") and hasAnyAncestor(hasTestTag("today.day.2026-10-22")))
            assertEquals(FontWeight.Normal, hint.fontWeight ?: FontWeight.Normal)
            assertTrue(hint.fontSize < chip.fontSize, "$hint $chip")
        }

    @Test
    fun `the other spots of a GO card are chips that are buttons and do not overlap`() =
        runComposeUiTest {
            show(TodayPreviewData.ready)
            scrollTo("today.day.2026-10-24")

            val chips = listOf("lake-weiss", "salt-lagoon").map { onNodeWithTag("today.alternative.2026-10-24.$it") }
            chips.forEach { chip ->
                chip.assert(hasClickAction()).assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
                assertTrue(chip.getUnclippedBoundsInRoot().let { it.bottom - it.top } >= Sizes.touchTarget)
            }
            val (first, second) = chips.map { it.getUnclippedBoundsInRoot() }
            assertTrue(second.left >= first.right + Spacing.s || second.top >= first.bottom, "The chips touch: $first $second")
        }

    @Test
    fun `a long spot name wraps inside its chip at twice the font size on a phone`() =
        runSkikoComposeUiTest(size = Size(PHONE_WIDTH_PX, PHONE_HEIGHT_PX), density = Density(PHONE_DENSITY)) {
            val long = "Sandbank Lagoon Windsurf and Kite Station"
            val ready = TodayPreviewData.ready.content as TodayState.Content.Ready
            val noGo = TodayPreviewData.gustyToday.copy(spots = TodayPreviewData.gustyToday.spots + SpotChipUi(SpotId("long"), long))
            show(TodayPreviewData.ready.copy(content = TodayState.Content.Ready(listOf(noGo) + ready.days.drop(1))), fontScale = 2f)

            val chip = onNodeWithTag("today.spot.2026-10-22.long").assert(hasText(long))
            val layouts = mutableListOf<TextLayoutResult>()
            onNodeWithText(long, useUnmergedTree = true)
                .fetchSemanticsNode()
                .config[SemanticsActions.GetTextLayoutResult]
                .action
                ?.invoke(layouts)
            val text = layouts.single()
            assertTrue(text.lineCount > 1 && !text.didOverflowWidth && !text.didOverflowHeight, "The name is cut: ${text.lineCount} lines")
            val card = onNodeWithTag("today.day.2026-10-22").getUnclippedBoundsInRoot()
            val pill = chip.getUnclippedBoundsInRoot()
            assertTrue(pill.left >= card.left && pill.right <= card.right, "The chip leaves its card: $pill $card")
            assertNothingCutOff(lastText = "Andrei drives, leaves at 08:30")
        }

    @Test
    fun `no text is cut off at twice the font size on a phone`() =
        runSkikoComposeUiTest(size = Size(PHONE_WIDTH_PX, PHONE_HEIGHT_PX), density = Density(PHONE_DENSITY)) {
            show(TodayPreviewData.ready, fontScale = 2f)

            assertNothingCutOff(lastText = "Andrei drives, leaves at 08:30")
        }

    @Test
    fun `no text is cut off at twice the font size in russian either`() =
        runSkikoComposeUiTest(size = Size(PHONE_WIDTH_PX, PHONE_HEIGHT_PX), density = Density(PHONE_DENSITY)) {
            Locale.setDefault(Locale.forLanguageTag("ru"))
            show(TodayPreviewData.ready, fontScale = 2f)

            assertNothingCutOff(lastText = "Andrei едет, выезд в 08:30")
        }

    @Test
    fun `on a phone the days are one under the other`() =
        runSkikoComposeUiTest(size = Size(PHONE_WIDTH_PX, PHONE_HEIGHT_PX), density = Density(PHONE_DENSITY)) {
            show(TodayPreviewData.ready)
            scrollTo("today.day.2026-10-23")

            val first = onNodeWithTag("today.day.2026-10-22").getUnclippedBoundsInRoot()
            val second = onNodeWithTag("today.day.2026-10-23").getUnclippedBoundsInRoot()
            assertEquals(first.left, second.left)
            assertTrue(second.top >= first.bottom, "$first $second")
        }

    @Test
    fun `where the three days do not fit in a row they stay one under the other`() =
        runSkikoComposeUiTest(size = Size(PORTRAIT_TABLET_WIDTH, PORTRAIT_TABLET_HEIGHT)) {
            show(TodayPreviewData.ready)
            scrollTo("today.day.2026-10-23")

            val first = onNodeWithTag("today.day.2026-10-22").getUnclippedBoundsInRoot()
            val second = onNodeWithTag("today.day.2026-10-23").getUnclippedBoundsInRoot()
            assertEquals(first.left, second.left)
            assertTrue(second.top >= first.bottom, "$first $second")
        }

    @Test
    fun `on a tablet the three days sit side by side`() =
        runSkikoComposeUiTest(size = Size(TABLET_WIDTH, TABLET_HEIGHT)) {
            show(TodayPreviewData.ready)

            val days =
                listOf("2026-10-22", "2026-10-23", "2026-10-24").map { date ->
                    onNodeWithTag("today.day.$date").getUnclippedBoundsInRoot()
                }
            assertEquals(1, days.map { it.top }.distinct().size, days.toString())
            assertTrue(days.zipWithNext().all { (left, right) -> right.left >= left.right }, days.toString())
        }

    @Test
    fun `on a tablet a banner across the days stops at a readable width`() =
        runSkikoComposeUiTest(size = Size(TABLET_WIDTH, TABLET_HEIGHT)) {
            show(TodayPreviewData.offline)

            val banner = onNodeWithTag("today.notice").getUnclippedBoundsInRoot()
            assertTrue(banner.right - banner.left <= Sizes.contentMaxWidth, banner.toString())
        }

    @Test
    fun `russian speakers get the screen in russian`() =
        runComposeUiTest {
            Locale.setDefault(Locale.forLanguageTag("ru"))
            show(TodayPreviewData.ready)
            scrollTo("today.day.2026-10-24")

            onNode(isHeading() and hasText("Едем?")).assertIsDisplayed()
            onNodeWithTag("today.header").assert(hasText("Обновлено 12 минут назад"))
            onNodeWithTag("today.day.2026-10-24")
                .assert(hasText("ПОГНАЛИ"))
                .assert(hasText("Суббота"))
                .assert(hasText("18–22 уз"))
                .assert(hasText("Выезжай до 10:30"))
                .assert(hasText("2 свободных места"))
            onNodeWithTag(
                "today.route.2026-10-24",
            ).assert(hasText("Маршрут")).assert(hasContentDescription("Показать маршрут до Nordstrand Bay на карте"))
            onNodeWithTag("today.day.2026-10-22").assert(hasText("НЕ СТОИТ")).assert(hasText("Ближайший хороший день: суббота"))
        }

    private companion object {
        // A 411 × 891 dp phone at 420 dpi.
        const val PHONE_WIDTH_PX = 1080f
        const val PHONE_HEIGHT_PX = 2340f
        const val PHONE_DENSITY = 2.625f

        // A 1280 × 800 dp tablet in landscape and in portrait, at the test's density of 1. In portrait two days would fit
        // in a row, three would not.
        const val TABLET_WIDTH = 1280f
        const val TABLET_HEIGHT = 800f
        const val PORTRAIT_TABLET_WIDTH = 800f
        const val PORTRAIT_TABLET_HEIGHT = 1280f
    }
}
