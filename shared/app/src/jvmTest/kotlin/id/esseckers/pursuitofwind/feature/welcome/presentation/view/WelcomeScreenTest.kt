package id.esseckers.pursuitofwind.feature.welcome.presentation.view

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import id.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme
import id.esseckers.pursuitofwind.testing.PHONE_DENSITY
import id.esseckers.pursuitofwind.testing.PHONE_SIZE
import id.esseckers.pursuitofwind.testing.checkTexts
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The welcome screen on the desktop runtime. */
@OptIn(ExperimentalTestApi::class)
class WelcomeScreenTest {
    private val systemLocale = Locale.getDefault()

    @BeforeTest
    fun english() {
        Locale.setDefault(Locale.ENGLISH)
    }

    @AfterTest
    fun restoreLocale() {
        Locale.setDefault(systemLocale)
    }

    @Test
    fun `the app says what it answers and get started moves on`() =
        runComposeUiTest {
            var started = 0
            var opened = 0
            setContent {
                PursuitOfWindTheme(
                    darkTheme = false,
                ) { WelcomeScreen(onGetStarted = { started++ }, onOpenPrivacyPolicy = { opened++ }) }
            }

            onNode(isHeading() and hasText("Pursuit Of Wind")).assertIsDisplayed()
            onNode(hasText("Know when to go.")).assertIsDisplayed()
            onNode(hasText("The window, the kite to take and when to leave")).assertIsDisplayed()
            onNodeWithTag("welcome.start").performScrollTo().assert(hasText("Get started")).performClick()

            assertEquals(1 to 0, started to opened)
            // No forecast is shown here, so its source is not named.
            onNodeWithTag("forecast.source").assertDoesNotExist()
        }

    @Test
    fun `russian speakers are welcomed in russian`() =
        runComposeUiTest {
            Locale.setDefault(Locale.forLanguageTag("ru"))
            setContent { PursuitOfWindTheme(darkTheme = false) { WelcomeScreen(onGetStarted = {}, onOpenPrivacyPolicy = {}) } }

            onNode(hasText("Знай, когда ехать.")).assertIsDisplayed()
            onNodeWithTag("welcome.start").performScrollTo().assert(hasText("Начать"))
            onNodeWithTag("welcome.privacy").assert(hasText("Продолжая, ты принимаешь политику конфиденциальности"))
        }

    @Test
    fun `the line under get started says what going on accepts and opens it`() =
        runComposeUiTest {
            var started = 0
            var opened = 0
            setContent {
                PursuitOfWindTheme(darkTheme = false) {
                    WelcomeScreen(onGetStarted = { started++ }, onOpenPrivacyPolicy = { opened++ })
                }
            }

            val line = onNodeWithTag("welcome.privacy").performScrollTo()
            line.assert(hasText("By continuing, you accept the privacy policy")).assertHeightIsAtLeast(48.dp)
            assertTrue(
                onNodeWithTag("welcome.start").getUnclippedBoundsInRoot().bottom <= line.getUnclippedBoundsInRoot().top,
                "The line is not under the button",
            )
            line.performClick()

            assertEquals(0 to 1, started to opened)
        }

    @Test
    fun `no text is cut off at twice the font size on a phone`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            setContent {
                CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, 2f)) {
                    PursuitOfWindTheme(darkTheme = false) { WelcomeScreen(onGetStarted = {}, onOpenPrivacyPolicy = {}) }
                }
            }

            val fit = checkTexts()

            assertTrue("Get started" in fit.checked, "The button was never measured: ${fit.checked}")
            assertTrue("By continuing, you accept the privacy policy" in fit.checked, "The line was never measured: ${fit.checked}")
            assertEquals(emptySet(), fit.cutOff)
        }
}
