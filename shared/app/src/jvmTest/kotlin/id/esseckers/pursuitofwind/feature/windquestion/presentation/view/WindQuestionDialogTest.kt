package id.esseckers.pursuitofwind.feature.windquestion.presentation.view

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import id.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme
import id.esseckers.pursuitofwind.core.ui.DayLabel
import id.esseckers.pursuitofwind.data.model.WindAnswer
import id.esseckers.pursuitofwind.feature.windquestion.presentation.model.WindQuestionIntent
import id.esseckers.pursuitofwind.feature.windquestion.presentation.model.WindQuestionUi
import id.esseckers.pursuitofwind.feature.windquestion.presentation.preview.windQuestionPreview
import kotlinx.datetime.DayOfWeek
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The question about the wind on the desktop runtime: how it reads and what its buttons send. */
@OptIn(ExperimentalTestApi::class)
class WindQuestionDialogTest {
    private val intents = mutableListOf<WindQuestionIntent>()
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
        question: WindQuestionUi = windQuestionPreview,
        density: Density? = null,
    ) {
        setContent {
            CompositionLocalProvider(LocalDensity provides (density ?: LocalDensity.current)) {
                PursuitOfWindTheme(darkTheme = false) { WindQuestionDialog(question, onIntent = { intents += it }) }
            }
        }
    }

    @Test
    fun `it names the session and the forecast and every answer is one press`() =
        runComposeUiTest {
            show()

            onNodeWithText("How was the wind?").assertIsDisplayed()
            onNodeWithTag("windquestion.body").assertTextEquals("Nordstrand Bay, today, 13:00–18:00. The forecast was 16–21 kn.")
            listOf("As forecast", "Weaker", "Stronger", "I didn’t ride").forEach { onNodeWithText(it).performScrollTo().performClick() }

            assertEquals(WindAnswer.entries.map { WindQuestionIntent.Answer(it) }, intents.toList<Any>())
        }

    @Test
    fun `in russian at twice the font size on a small screen every answer can be reached`() =
        runSkikoComposeUiTest(size = Size(SMALL_WIDTH, SMALL_HEIGHT), density = Density(1f)) {
            Locale.setDefault(Locale.forLanguageTag("ru"))
            show(windQuestionPreview.copy(day = DayLabel.Weekday(DayOfWeek.SATURDAY)), density = Density(1f, fontScale = 2f))

            onNodeWithTag("windquestion.body").assertTextEquals("Nordstrand Bay, суббота, 13:00–18:00. Прогноз: 16–21 уз.")
            listOf("Совпало", "Слабее", "Сильнее", "Не ездил").forEach { onNodeWithText(it).performScrollTo().assertIsDisplayed() }
        }

    private companion object {
        /** A small phone held sideways, in dp: the test's density is 1. */
        const val SMALL_WIDTH = 640f
        const val SMALL_HEIGHT = 360f
    }
}
