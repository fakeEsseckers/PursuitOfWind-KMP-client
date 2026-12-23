package io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.view

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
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
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.isNotEnabled
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import io.github.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Sizes
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.Selection
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailIntent
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailState
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.preview.SpotDetailPreviewData
import io.github.esseckers.pursuitofwind.testing.ScriptedSpotMap
import java.util.Locale
import kotlin.math.abs
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours

/** The spot detail screen on the desktop runtime: what each state shows, what its controls send, and how it reads. */
@OptIn(ExperimentalTestApi::class)
class SpotDetailScreenTest {
    private val intents = mutableListOf<SpotDetailIntent>()
    private var backs = 0
    private var mapOpened = 0
    private val routes = mutableListOf<GeoPoint>()
    private val record: (GeoPoint) -> Unit = { routes += it }
    private var sourceOpened = 0
    private val map = ScriptedSpotMap()
    private val systemLocale = Locale.getDefault()
    private val data = SpotDetailPreviewData

    /** The hour of the chart that is selected. */
    private val selectedHour =
        SemanticsMatcher("the selected hour") { node ->
            node.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("spot.hour.") == true &&
                node.config.getOrNull(SemanticsProperties.Selected) == true
        }

    @BeforeTest
    fun english() {
        Locale.setDefault(Locale.ENGLISH)
    }

    @AfterTest
    fun restoreLocale() {
        Locale.setDefault(systemLocale)
    }

    private fun ComposeUiTest.show(
        state: SpotDetailState,
        fontScale: Float = 1f,
    ) {
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                PursuitOfWindTheme(darkTheme = false) {
                    SpotDetailScreen(
                        state = state,
                        map = map,
                        onIntent = { intents += it },
                        onBack = { backs++ },
                        onOpenMap = { mapOpened++ },
                        onRoute = record,
                        onOpenForecastSource = { sourceOpened++ },
                    )
                }
            }
        }
    }

    @Test
    fun `the header names the spot and says how far it is and how old the forecast is`() =
        runComposeUiTest {
            show(data.ready)

            onNode(isHeading() and hasText("Nordstrand Bay"))
                .assertIsDisplayed()
                .assert(hasText("2 h drive · Updated 25 min ago"))
        }

    @Test
    fun `the chart is headed by the day, and tomorrow's by its name`() =
        runComposeUiTest {
            var state by mutableStateOf(data.ready)
            setContent {
                PursuitOfWindTheme {
                    SpotDetailScreen(
                        state = state,
                        map = map,
                        onIntent = {},
                        onBack = {},
                        onOpenMap = {},
                        onRoute = {},
                        onOpenForecastSource = {},
                    )
                }
            }

            onNodeWithTag("spot.day").assert(isHeading()).assert(hasText("Today"))
            state = data.tomorrow
            onNodeWithTag("spot.day").assert(hasText("Tomorrow"))
        }

    @Test
    fun `there are no day chips and no list of windows`() =
        runComposeUiTest {
            show(data.ready)

            onNodeWithTag("spot.day.2026-10-24").assertDoesNotExist()
            onNodeWithTag("spot.day.2026-10-25").assertDoesNotExist()
            onNodeWithTag("spot.windows").assertDoesNotExist()
            onNodeWithTag("spot.window.4").assertDoesNotExist()
            onNodeWithText("Windows").assertDoesNotExist()
            onNodeWithText("Hour by hour").assertDoesNotExist()
        }

    @Test
    fun `a window is read out on the hours it covers and the legend says what the highlight is`() =
        runComposeUiTest {
            show(data.ready)

            onNodeWithTag("spot.hour.5")
                .assert(hasContentDescription("Today 13:00: 20 kn, gusts 25 kn, wind from the west, GO, in your session"))
            onNodeWithTag("spot.hour.0").assert(hasContentDescription("Today 08:00: 9 kn, gusts 14 kn, wind from the southwest, NO-GO"))
            onNodeWithText(
                "Bars: mean wind. Ticks: gusts. Band: weather models. Shaded: dark. Highlight: your session.",
            ).assertIsDisplayed()
        }

    @Test
    fun `every hour of the chart reads as text and a tap shows its details`() =
        runComposeUiTest {
            show(data.ready)

            onNodeWithTag("spot.hour.5")
                .assert(hasClickAction())
                .performClick()
            onNodeWithTag("spot.hour.0").assert(hasContentDescription("Today 08:00:", substring = true))

            assertEquals(listOf<SpotDetailIntent>(SpotDetailIntent.SelectHour(data.saturday8am + 5.hours)), intents)
        }

    @Test
    fun `the selected hour is marked for screen readers and shown in one line`() =
        runComposeUiTest {
            show(data.ready)

            onNodeWithTag("spot.hour.4").assertIsSelected()
            onNodeWithTag("spot.hour.5").assertIsNotSelected()
            onNodeWithTag("spot.details")
                .assert(hasText("12:00"))
                .assert(hasText("GO"))
                .assert(hasText("wind from the southwest", substring = true))
                .assert(hasText("14 °C"))
            // A GO has nothing to explain, and the models are not listed.
            onNodeWithTag("spot.reason", useUnmergedTree = true).assertDoesNotExist()
            onNodeWithText("Models", substring = true, useUnmergedTree = true).assertDoesNotExist()
        }

    @Test
    fun `the line of a NO-GO hour says its most severe reason in words`() =
        runComposeUiTest {
            show(data.state { it.copy(selection = Selection.Hour(data.saturday8am)) })

            // 08:00 is both before the riding hours and too light: the line says the more severe one, and only that.
            onNodeWithTag("spot.details")
                .assert(hasText("NO-GO"))
                .assert(hasText("08:00"))
                .assert(hasText("Outside your riding hours"))
            onNodeWithTag("spot.reason", useUnmergedTree = true).assert(hasText("Outside your riding hours"))
            onNodeWithText("Not enough wind", useUnmergedTree = true).assertDoesNotExist()
            onNodeWithText("Models", substring = true, useUnmergedTree = true).assertDoesNotExist()
        }

    @Test
    fun `the selected hour is in view on the first frame`() =
        runComposeUiTest {
            mainClock.autoAdvance = false
            show(data.ready)

            onNode(selectedHour).assertIsDisplayed()
        }

    @Test
    fun `the map preview is above the chart, as tall as it and one button that opens the map`() =
        runSkikoComposeUiTest(size = Size(PHONE_WIDTH_PX, PHONE_HEIGHT_PX), density = Density(PHONE_DENSITY)) {
            show(data.ready)

            val preview =
                onNodeWithTag("spot.map")
                    .assert(hasContentDescription("Map of Nordstrand Bay"))
                    .assert(hasClickAction())
            onNodeWithTag("map.preview", useUnmergedTree = true).assertExists()
            val mapBounds = preview.getUnclippedBoundsInRoot()
            val chartBounds = onNodeWithTag("spot.chart").getUnclippedBoundsInRoot()
            assertEquals((chartBounds.bottom - chartBounds.top).value, (mapBounds.bottom - mapBounds.top).value, 0.5f)
            assertTrue(mapBounds.bottom <= chartBounds.top, "$mapBounds $chartBounds")

            preview.performClick()
            assertEquals(1, mapOpened)
            val shown = checkNotNull(runOnIdle { map.preview })
            assertTrue(shown.preview)
            assertEquals(data.spot().spot.location, shown.pin)
            assertEquals(data.spot().spot.water, shown.water)
        }

    @Test
    fun `the preview tells the screen whether the base map loaded and a failure puts a quiet placeholder in its place`() =
        runComposeUiTest {
            var state by mutableStateOf(data.ready)
            setContent {
                PursuitOfWindTheme {
                    SpotDetailScreen(
                        state = state,
                        map = map,
                        onIntent = { intents += it },
                        onBack = {},
                        onOpenMap = {},
                        onRoute = {},
                        onOpenForecastSource = {},
                    )
                }
            }

            onNodeWithTag("spot.map.offline", useUnmergedTree = true).assertDoesNotExist()
            runOnIdle { map.previewBaseMap(loaded = false) }
            state = data.mapOffline

            onNodeWithTag("spot.map.offline", useUnmergedTree = true).assertIsDisplayed()
            onNodeWithText("The map did not load. Check your connection.", useUnmergedTree = true).assertIsDisplayed()
            // Nothing else on the screen is touched: the chart, the line, and the preview is still the button.
            onNodeWithTag("spot.chart").assertIsDisplayed()
            onNodeWithTag("spot.details").assertIsDisplayed()
            onNodeWithTag("spot.map").assert(hasClickAction())
            assertEquals(listOf<SpotDetailIntent>(SpotDetailIntent.BaseMap(loaded = false)), intents)
        }

    @Test
    fun `a spot the rider follows has no button to add it`() =
        runComposeUiTest {
            show(data.ready)

            onNodeWithTag("spot.add").assertDoesNotExist()
        }

    @Test
    fun `a spot of the catalog shows its forecast without a drive and offers Add to mine`() =
        runComposeUiTest {
            show(data.catalogSpot)

            onNode(isHeading() and hasText("Nordstrand Bay")).assert(hasText("Updated 25 min ago"))
            onNodeWithTag("spot.chart").assertIsDisplayed()
            onNodeWithTag("spot.add").assertIsDisplayed().assert(hasText("Add to mine")).performClick()

            assertEquals(listOf<SpotDetailIntent>(SpotDetailIntent.Add), intents)
        }

    @Test
    fun `while a spot is added the button is busy and takes no taps, and a failure says why above it`() =
        runComposeUiTest {
            var state by mutableStateOf(data.adding)
            setContent {
                PursuitOfWindTheme {
                    SpotDetailScreen(
                        state = state,
                        map = map,
                        onIntent = { intents += it },
                        onBack = {},
                        onOpenMap = {},
                        onRoute = {},
                        onOpenForecastSource = {},
                    )
                }
            }

            onNodeWithTag("spot.add").assertIsDisplayed().assert(isNotEnabled()).performClick()
            assertEquals(emptyList(), intents)

            state = data.addFailed
            onNodeWithTag("spot.addError").assert(hasText("No connection. Check your internet and try again."))
            onNodeWithTag("spot.add").assertIsDisplayed().performClick()
            assertEquals(listOf<SpotDetailIntent>(SpotDetailIntent.Add), intents)
        }

    @Test
    fun `the content ends clear of the floating button on a phone`() =
        runSkikoComposeUiTest(size = Size(PHONE_WIDTH_PX, PHONE_HEIGHT_PX), density = Density(PHONE_DENSITY)) {
            show(data.catalogSpot)

            // To the very end of the content: scrolling its last line into view would stop as soon as it shows.
            onNodeWithTag("spot.ready").performTouchInput { repeat(4) { swipeUp() } }
            val credit = onNodeWithTag("forecast.source").getUnclippedBoundsInRoot()
            val button = onNodeWithTag("spot.add").getUnclippedBoundsInRoot()
            assertTrue(credit.bottom <= button.top, "$credit $button")
            // Bottom centre.
            val buttonCentre =
                onNodeWithTag("spot.add")
                    .fetchSemanticsNode()
                    .boundsInRoot.center.x
            assertEquals(onRoot().fetchSemanticsNode().size.width / 2f, buttonCentre, 1f)
        }

    @Test
    fun `every spot with a forecast has a Route button at the bottom, which is a big button that sends the spot's place`() =
        runSkikoComposeUiTest(size = Size(PHONE_WIDTH_PX, PHONE_HEIGHT_PX), density = Density(PHONE_DENSITY)) {
            show(data.ready)

            onNodeWithTag("spot.add").assertDoesNotExist()
            onNodeWithTag("spot.route")
                .assertIsDisplayed()
                .assert(hasText("Route"))
                .assert(hasContentDescription("Show the route to Nordstrand Bay in maps"))
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
                .performClick()

            assertEquals(listOf(data.ready.route), routes)
            assertEquals(GeoPoint(54.50, 8.80), routes.single())
            val button = onNodeWithTag("spot.route").getUnclippedBoundsInRoot()
            assertTrue(button.height >= Sizes.touchTarget && button.width >= Sizes.touchTarget, "$button")
            // Bottom centre, above the bottom edge.
            val bounds = onNodeWithTag("spot.route").fetchSemanticsNode().boundsInRoot
            assertEquals(onRoot().fetchSemanticsNode().size.width / 2f, bounds.center.x, 1f)
            assertTrue(bounds.bottom <= onRoot().fetchSemanticsNode().size.height)
        }

    @Test
    fun `a spot of the catalog has both buttons, Add to mine above Route, and the content scrolls clear of both`() =
        runSkikoComposeUiTest(size = Size(PHONE_WIDTH_PX, PHONE_HEIGHT_PX), density = Density(PHONE_DENSITY)) {
            show(data.catalogSpot)

            onNodeWithTag("spot.route").assertIsDisplayed().performClick()
            assertEquals(listOf(GeoPoint(54.50, 8.80)), routes)
            onNodeWithTag("spot.ready").performTouchInput { repeat(4) { swipeUp() } }
            val credit = onNodeWithTag("forecast.source").getUnclippedBoundsInRoot()
            val add = onNodeWithTag("spot.add").getUnclippedBoundsInRoot()
            val route = onNodeWithTag("spot.route").getUnclippedBoundsInRoot()
            assertTrue(add.bottom <= route.top, "$add $route")
            assertTrue(credit.bottom <= add.top, "$credit $add")
        }

    @Test
    fun `the forecast ends with the disclaimer and the credit to its source, which opens the source's site`() =
        runSkikoComposeUiTest(size = Size(PHONE_WIDTH_PX, PHONE_HEIGHT_PX), density = Density(PHONE_DENSITY)) {
            show(data.ready)

            onNodeWithTag("spot.ready").performTouchInput { repeat(4) { swipeUp() } }
            onNodeWithText("is not safety advice", substring = true).assertIsDisplayed()
            val disclaimer = onNodeWithText("is not safety advice", substring = true).getUnclippedBoundsInRoot()
            val credit = onNodeWithTag("forecast.source").getUnclippedBoundsInRoot()
            assertTrue(disclaimer.bottom <= credit.top, "$disclaimer $credit")
            assertTrue(credit.height >= Sizes.touchTarget, "$credit")
            // Clear of "Route", so a press reaches the credit and not the button over the content.
            assertTrue(credit.bottom <= onNodeWithTag("spot.route").getUnclippedBoundsInRoot().top, "$credit")
            onNodeWithTag("forecast.source")
                .assertIsDisplayed()
                .assert(hasText("Weather data by Open-Meteo.com"))
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
                .performClick()

            assertEquals(1, sourceOpened)
            assertEquals(emptyList(), routes)
        }

    @Test
    fun `both buttons and a failure above them fit a narrow phone at twice the font size`() =
        runSkikoComposeUiTest(size = Size(NARROW_WIDTH_PX, PHONE_HEIGHT_PX), density = Density(PHONE_DENSITY)) {
            show(data.addFailed, fontScale = 2f)

            val width = onRoot().fetchSemanticsNode().size.width
            val height = onRoot().fetchSemanticsNode().size.height
            listOf("spot.addError", "spot.add", "spot.route").forEach { tag ->
                val bounds = onNodeWithTag(tag).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
                assertTrue(bounds.left >= 0f && bounds.right <= width && bounds.bottom <= height, "$tag $bounds")
            }
            onAllNodes(hasText("Route") or hasText("Add to mine"), useUnmergedTree = true).fetchSemanticsNodes().forEach { node ->
                val layouts = mutableListOf<TextLayoutResult>()
                node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(layouts)
                assertTrue(
                    layouts.none { it.didOverflowHeight } && node.boundsInRoot.left >= 0f && node.boundsInRoot.right <= width,
                    "${node.config}",
                )
            }
        }

    @Test
    fun `a spot that is known has Route even while its forecast loads or failed, an unknown one has none`() =
        runComposeUiTest {
            var state by mutableStateOf(data.loading)
            setContent {
                PursuitOfWindTheme {
                    SpotDetailScreen(
                        state = state,
                        map = map,
                        onIntent = {},
                        onBack = {},
                        onOpenMap = {},
                        onRoute = record,
                        onOpenForecastSource = {},
                    )
                }
            }

            onNodeWithTag("spot.route").assertIsDisplayed()
            state = data.error
            onNodeWithTag("spot.route").assertIsDisplayed().performClick()
            assertEquals(listOf(GeoPoint(54.5, 8.8)), routes)
            state = data.notFound
            onNodeWithTag("spot.route").assertDoesNotExist()
        }

    @Test
    fun `time runs left to right in right to left languages too`() =
        runComposeUiTest {
            setContent {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                    PursuitOfWindTheme {
                        SpotDetailScreen(
                            state = data.ready,
                            map = map,
                            onIntent = {},
                            onBack = {},
                            onOpenMap = {},
                            onRoute = {},
                            onOpenForecastSource = {},
                        )
                    }
                }
            }

            val first = onNodeWithTag("spot.hour.0").fetchSemanticsNode().boundsInRoot
            val second = onNodeWithTag("spot.hour.1").fetchSemanticsNode().boundsInRoot
            assertTrue(first.left < second.left)
        }

    @Test
    fun `back is a button in the top bar and screen readers can refresh from the title`() =
        runComposeUiTest {
            show(data.ready)

            onNodeWithContentDescription("Back").performClick()
            // No button for it: pulling down refreshes, and the title carries the action for those who cannot pull.
            onNodeWithContentDescription("Refresh").assertDoesNotExist()
            val refresh =
                onNode(isHeading() and hasText("Nordstrand Bay"))
                    .fetchSemanticsNode()
                    .config[SemanticsActions.CustomActions]
                    .single { it.label == "Refresh" }
            runOnIdle { refresh.action() }

            assertEquals(1, backs)
            assertEquals(listOf<SpotDetailIntent>(SpotDetailIntent.Refresh), intents)
        }

    @Test
    fun `offline the chart stays with a notice and a retry button`() =
        runComposeUiTest {
            show(data.offline)

            onNodeWithTag("spot.notice").assert(hasText("No connection. Showing the last saved forecast."))
            onNodeWithTag("spot.chart").assertIsDisplayed()
            onNodeWithTag("spot.retry").performClick()

            assertEquals(listOf<SpotDetailIntent>(SpotDetailIntent.Refresh), intents)
        }

    @Test
    fun `while the retry runs the notice stays where it is and has no button`() =
        runComposeUiTest {
            var state by mutableStateOf(data.offline)
            setContent {
                PursuitOfWindTheme(darkTheme = false) {
                    SpotDetailScreen(
                        state = state,
                        map = map,
                        onIntent = { intents += it },
                        onBack = {},
                        onOpenMap = {},
                        onRoute = {},
                        onOpenForecastSource = {},
                    )
                }
            }
            val notice = onNodeWithTag("spot.notice").getUnclippedBoundsInRoot()
            val button = onNodeWithTag("spot.retry").getUnclippedBoundsInRoot()
            val press: TouchInjectionScope.() -> Unit = {
                click(Offset(((button.left + button.right) / 2).toPx(), ((button.top + button.bottom) / 2).toPx()))
            }
            onRoot().performTouchInput(press)
            assertEquals(listOf<SpotDetailIntent>(SpotDetailIntent.Refresh), intents)

            state = data.offline.copy(isRefreshing = true)
            waitForIdle()

            onNodeWithTag("spot.notice").assert(hasText("No connection. Showing the last saved forecast."))
            assertEquals(notice, onNodeWithTag("spot.notice").getUnclippedBoundsInRoot())
            onNodeWithTag("spot.retry").assertDoesNotExist()
            onNodeWithText("Retry").assertDoesNotExist()
            // A press where the button was starts nothing more.
            onRoot().performTouchInput(press)
            assertEquals(listOf<SpotDetailIntent>(SpotDetailIntent.Refresh), intents)

            // The retry failed too: the same notice, and its button is back where it was.
            state = data.offline
            waitForIdle()

            assertEquals(notice, onNodeWithTag("spot.notice").getUnclippedBoundsInRoot())
            assertEquals(button, onNodeWithTag("spot.retry").getUnclippedBoundsInRoot())
            onNodeWithTag("spot.retry").performClick()
            assertEquals(listOf<SpotDetailIntent>(SpotDetailIntent.Refresh, SpotDetailIntent.Refresh), intents)
        }

    @Test
    fun `loading and the error and a spot that is not found each have their own state`() =
        runComposeUiTest {
            var state by mutableStateOf(data.loading)
            setContent {
                PursuitOfWindTheme {
                    SpotDetailScreen(
                        state = state,
                        map = map,
                        onIntent = { intents += it },
                        onBack = {},
                        onOpenMap = {},
                        onRoute = {},
                        onOpenForecastSource = {},
                    )
                }
            }

            onNodeWithTag("spot.loading").assert(hasContentDescription("Loading the forecast"))
            state = data.error
            onNodeWithTag("spot.error").assert(hasAnyDescendant(hasText("No connection. Check your internet and try again.")))
            onNodeWithTag("spot.retry").performClick()
            state = data.notFound
            onNodeWithTag("spot.missing").assert(hasAnyDescendant(hasText("Spot not found")))
            onNodeWithTag("spot.add").assertDoesNotExist()

            assertEquals(listOf<SpotDetailIntent>(SpotDetailIntent.Refresh), intents)
        }

    @Test
    fun `russian speakers get the screen in russian`() =
        runComposeUiTest {
            Locale.setDefault(Locale.forLanguageTag("ru"))
            show(data.catalogSpot)

            onNode(isHeading() and hasText("Nordstrand Bay")).assert(hasText("Обновлено 25 минут назад"))
            onNodeWithTag("spot.hour.5")
                .assert(hasContentDescription("Сегодня 13:00: 20 уз, порывы 25 уз, ветер западный, ПОГНАЛИ, в твоей сессии"))
            onNodeWithTag("spot.details").assert(hasText("ветер юго-западный", substring = true))
            onNodeWithTag("spot.map").assert(hasContentDescription("Карта: Nordstrand Bay"))
            onNodeWithTag("spot.add").assert(hasText("Добавить к моим"))
            onNodeWithTag(
                "spot.route",
            ).assert(hasText("Маршрут")).assert(hasContentDescription("Показать маршрут до Nordstrand Bay на карте"))
            onNodeWithTag("spot.day").assert(hasText("Сегодня"))
        }

    @Test
    fun `no text is cut off at twice the font size on a phone`() =
        runSkikoComposeUiTest(size = Size(PHONE_WIDTH_PX, PHONE_HEIGHT_PX), density = Density(PHONE_DENSITY)) {
            show(data.state { it.copy(selection = Selection.Hour(data.saturday8am)) }, fontScale = 2f)

            val screenWidth = onRoot().fetchSemanticsNode().size.width
            val checked = mutableSetOf<String>()
            val cutOff = mutableSetOf<String>()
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
                    if (layouts.any { it.didOverflowHeight } || node.boundsInRoot.left < 0f || node.boundsInRoot.right > screenWidth) {
                        cutOff += text
                    }
                }

            assertTrue(checked.any { it == "Weather data by Open-Meteo.com" }, "The end of the screen was never measured: $checked")
            assertTrue(checked.any { it == "Outside your riding hours" }, "The reason was never measured: $checked")
            assertEquals(emptySet(), cutOff)
        }

    @Test
    fun `the details line wraps at twice the font size and shows every part`() =
        runSkikoComposeUiTest(size = Size(PHONE_WIDTH_PX, PHONE_HEIGHT_PX), density = Density(PHONE_DENSITY)) {
            show(data.ready, fontScale = 2f)

            onNodeWithTag("spot.details").performScrollTo().assertIsDisplayed()
            val line = onNodeWithTag("spot.details").getUnclippedBoundsInRoot()
            assertTrue(line.bottom > line.top)
            onNodeWithTag("spot.details").assert(hasText("12:00")).assert(hasText("GO")).assert(hasText("14 °C"))
        }

    private fun ComposeUiTest.hourBounds(index: Int) = onNodeWithTag("spot.hour.$index").fetchSemanticsNode().boundsInRoot

    @Test
    fun `with eight hours left the hours share the width to the right edge and the chart does not scroll`() =
        runSkikoComposeUiTest(size = Size(PHONE_WIDTH_PX, PHONE_HEIGHT_PX), density = Density(PHONE_DENSITY)) {
            show(data.lateToday)

            val chart = onNodeWithTag("spot.chart").fetchSemanticsNode().boundsInRoot
            val widths = (0 until LATE_HOURS).map { hourBounds(it).width }
            assertTrue(widths.all { abs(it - widths.first()) <= 1f }, "$widths")
            val minimum = Sizes.chartHour.value * PHONE_DENSITY
            assertTrue(widths.first() > minimum, "${widths.first()} is not wider than $minimum")
            assertEquals(chart.right, hourBounds(LATE_HOURS - 1).right, 1f)
            assertEquals(hourBounds(0).right, hourBounds(1).left, 1f)

            val before = hourBounds(0).left
            onNodeWithTag("spot.chart").performTouchInput { swipeLeft() }
            assertEquals(before, hourBounds(0).left, 0.5f)

            onNodeWithTag("spot.hour.${LATE_HOURS - 1}").performClick()
            assertEquals(listOf<SpotDetailIntent>(SpotDetailIntent.SelectHour(data.saturday8am + 15.hours)), intents)
        }

    @Test
    fun `the selection frame stands on its hour at the stretched width`() =
        runSkikoComposeUiTest(size = Size(PHONE_WIDTH_PX, PHONE_HEIGHT_PX), density = Density(PHONE_DENSITY)) {
            show(data.lateToday)

            val selected =
                (0 until LATE_HOURS).single {
                    onNodeWithTag("spot.hour.$it").fetchSemanticsNode().config.getOrNull(SemanticsProperties.Selected) ==
                        true
                }
            val frame = onNodeWithTag("spot.chart.selection").fetchSemanticsNode().boundsInRoot
            val cell = hourBounds(selected)
            assertEquals(cell.left, frame.left, 1f)
            assertEquals(cell.width, frame.width, 1.5f)
        }

    @Test
    fun `two hours left are two wide slots with the chart still ending at the edge`() =
        runSkikoComposeUiTest(size = Size(PHONE_WIDTH_PX, PHONE_HEIGHT_PX), density = Density(PHONE_DENSITY)) {
            show(data.almostMidnight)

            val chart = onNodeWithTag("spot.chart").fetchSemanticsNode().boundsInRoot
            assertEquals(chart.right, hourBounds(1).right, 1f)
            assertEquals(hourBounds(0).width, hourBounds(1).width, 1f)
            onNodeWithTag("spot.hour.2").assertDoesNotExist()
        }

    @Test
    fun `a whole day keeps the hours at their width and the chart scrolls`() =
        runSkikoComposeUiTest(size = Size(PHONE_WIDTH_PX, PHONE_HEIGHT_PX), density = Density(PHONE_DENSITY)) {
            show(data.tomorrow)

            val minimum = Sizes.chartHour.value * PHONE_DENSITY
            assertEquals(minimum, hourBounds(0).width, 1f)
            val chart = onNodeWithTag("spot.chart").fetchSemanticsNode().boundsInRoot
            val before = onNodeWithTag("spot.hour.0").fetchSemanticsNode().boundsInRoot.left
            onNodeWithTag("spot.chart").performTouchInput { swipeLeft() }
            val after = onNodeWithTag("spot.hour.0").fetchSemanticsNode().boundsInRoot.left
            assertTrue(after < before, "$before -> $after in $chart")
        }

    private companion object {
        // A 411 × 891 dp phone at 420 dpi.
        const val PHONE_WIDTH_PX = 1080f
        const val PHONE_HEIGHT_PX = 2340f
        const val PHONE_DENSITY = 2.625f

        // A 320 dp wide phone.
        const val NARROW_WIDTH_PX = 840f

        // 16:11 leaves the hours from 16:00 to midnight.
        const val LATE_HOURS = 8
    }
}
