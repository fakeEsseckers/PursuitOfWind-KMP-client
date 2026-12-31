package id.esseckers.pursuitofwind.feature.profile.presentation.view

import androidx.compose.foundation.layout.height
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTest
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isHeading
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.test.v2.runSkikoComposeUiTest
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import id.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme
import id.esseckers.pursuitofwind.core.ui.Step
import id.esseckers.pursuitofwind.core.ui.formatKiteSize
import id.esseckers.pursuitofwind.data.model.AppLanguage
import id.esseckers.pursuitofwind.data.model.WindUnit
import id.esseckers.pursuitofwind.engine.model.SkillLevel
import id.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileEdit
import id.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileIntent
import id.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileLimits
import id.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileMode
import id.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileState
import id.esseckers.pursuitofwind.feature.profile.presentation.preview.ProfilePreviewData
import id.esseckers.pursuitofwind.feature.profile.presentation.viewmodel.ProfileReducer
import id.esseckers.pursuitofwind.feature.profile.presentation.viewmodel.ProfileResult
import id.esseckers.pursuitofwind.testing.PHONE_DENSITY
import id.esseckers.pursuitofwind.testing.PHONE_SIZE
import id.esseckers.pursuitofwind.testing.checkTexts
import java.util.Locale
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The profile form on the desktop runtime: what each state shows, what its fields and buttons send, and how it reads. */
@OptIn(ExperimentalTestApi::class)
class ProfileScreenTest {
    private val intents = mutableListOf<ProfileIntent>()
    private var backs = 0
    private var policyOpened = 0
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
        state: ProfileState,
        mode: ProfileMode = ProfileMode.TAB,
        fontScale: Float = 1f,
        alertsOffered: Boolean = true,
    ) {
        setContent {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                PursuitOfWindTheme(darkTheme = false) {
                    ProfileScreen(
                        state = state,
                        mode = mode,
                        onIntent = { intents += it },
                        onBack = { backs++ },
                        onOpenPrivacyPolicy = { policyOpened++ },
                        alertsOffered = alertsOffered,
                        deletionOffered = true,
                    )
                }
            }
        }
    }

    private fun edits(): List<ProfileEdit> = intents.filterIsInstance<ProfileIntent.Edit>().map { it.edit }

    @Test
    fun `onboarding asks for the weight, the level and the kites, and each answer and continue reach the view model`() =
        runComposeUiTest {
            show(ProfilePreviewData.empty, mode = ProfileMode.SET_UP)

            onNode(isHeading() and hasText("About you")).assertIsDisplayed()
            onNodeWithTag("profile.weight").performTextInput("62,5")
            onNodeWithTag("profile.level.ADVANCED").performScrollTo().performClick()
            onNodeWithTag("profile.kite.9").performScrollTo().performClick()
            onNodeWithTag("profile.save").assert(hasText("Continue")).performClick()
            onNodeWithContentDescription("Back").performClick()

            assertEquals(
                listOf(
                    ProfileEdit.Weight("62,5"),
                    ProfileEdit.Level(SkillLevel.ADVANCED),
                    ProfileEdit.Kite(9.0, owned = true),
                ),
                edits(),
            )
            assertEquals(ProfileIntent.Save, intents.last())
            assertEquals(1, backs)
        }

    @Test
    fun `onboarding leaves the rest to the profile and says where it is`() =
        runComposeUiTest {
            show(ProfilePreviewData.empty, mode = ProfileMode.SET_UP)

            onNodeWithText(
                "Riding hours, wind units and notifications can be changed any time in Profile.",
            ).performScrollTo().assertIsDisplayed()
            for (later in listOf("unit.KNOTS", "language.SYSTEM", "alerts", "more")) onNodeWithTag("profile.$later").assertDoesNotExist()
        }

    @Test
    fun `the tab has them all, and a unit picked there reaches the view model`() =
        runComposeUiTest {
            show(ProfilePreviewData.saved)

            for (setting in listOf("language.SYSTEM", "alerts", "more")) onNodeWithTag("profile.$setting").assertExists()
            onNodeWithText("can be changed any time in Profile", substring = true).assertDoesNotExist()
            onNodeWithTag("profile.unit.METERS_PER_SECOND").performScrollTo().performClick()

            assertEquals(listOf<ProfileEdit>(ProfileEdit.Units(WindUnit.METERS_PER_SECOND)), edits())
        }

    @Test
    fun `the weight takes a number with a comma and nothing else`() =
        runComposeUiTest {
            show(ProfilePreviewData.empty, mode = ProfileMode.SET_UP)

            onNodeWithTag("profile.weight").performTextInput("8a")
            onNodeWithTag("profile.weight").performTextInput("62,5")

            assertEquals(listOf(ProfileEdit.Weight("62,5")), edits())
            onNodeWithTag("profile.weight").assert(hasText("62,5"))
        }

    @Test
    fun `errors show under their fields and hidden settings open to show theirs`() =
        runComposeUiTest {
            show(ProfilePreviewData.invalid)

            onNodeWithText("Between 30 and 200 kg").assertExists()
            onNodeWithText("Must be above your lowest wind").performScrollTo().assertIsDisplayed()
            // Over the button too, which may be far from the first field with an error.
            onNodeWithTag("profile.fixFields").assertIsDisplayed().assert(hasText("Check the fields marked above."))
        }

    @Test
    fun `more settings stay open once their error is fixed`() =
        runComposeUiTest {
            var state by mutableStateOf(ProfilePreviewData.invalid)
            setContent { PursuitOfWindTheme(darkTheme = false) { ProfileScreen(state = state, mode = ProfileMode.TAB, onIntent = {}) } }

            onNodeWithTag("profile.maxWind").performScrollTo().assertIsDisplayed()
            state = state.copy(errors = emptyMap())
            onNodeWithTag("profile.maxWind").performScrollTo().assertIsDisplayed()
            onNodeWithTag("profile.fixFields").assertDoesNotExist()
        }

    @Test
    fun `level and unit are one choice each and kites are a set`() =
        runComposeUiTest {
            show(ProfilePreviewData.saved)

            onNodeWithTag("profile.level.INTERMEDIATE").assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
            onNodeWithTag(
                "profile.unit.KNOTS",
            ).performScrollTo().assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
            onNodeWithTag("profile.kite.9").performScrollTo().assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Checkbox))
        }

    @Test
    fun `the button floats over the form in reach wherever it is scrolled to and the last field clears it`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(ProfilePreviewData.invalid)

            // At the top of a form longer than the screen, with nothing scrolled.
            val atTop = onNodeWithTag("profile.save").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            onNodeWithTag("profile.weight").assertIsDisplayed()
            onNodeWithTag("profile.maxWind").performScrollTo().assertIsDisplayed()
            val atEnd = onNodeWithTag("profile.save").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            val form = onNodeWithTag("profile.form").fetchSemanticsNode().boundsInRoot
            val said = onNodeWithTag("profile.fixFields").assertIsDisplayed().fetchSemanticsNode().boundsInRoot

            assertEquals(atTop, atEnd)
            assertEquals(onRoot().fetchSemanticsNode().boundsInRoot.bottom, form.bottom, 0.5f)
            onNodeWithTag("profile.form").performSemanticsAction(SemanticsActions.ScrollBy) { scroll -> scroll(0f, 100_000f) }
            waitForIdle()
            val last = onNodeWithTag("profile.delete").fetchSemanticsNode().boundsInRoot
            assertTrue(last.bottom <= said.top, "The end of the form $last stays under what the button says $said")
            assertTrue(said.bottom <= atEnd.top, "What the button says $said is under the button $atEnd")
            onNodeWithTag("profile.save").performClick()
            assertEquals(listOf<ProfileIntent>(ProfileIntent.Save), intents)
        }

    @Test
    fun `a field that takes focus moves out from behind the button`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(ProfilePreviewData.invalid)

            onNodeWithTag("profile.maxWind").requestFocus()
            waitForIdle()

            val field = onNodeWithTag("profile.maxWind").fetchSemanticsNode().boundsInRoot
            val button = onNodeWithTag("profile.save").fetchSemanticsNode().boundsInRoot
            assertTrue(field.bottom <= button.top, "The field $field is behind the button $button")
            // Saving ends the typing: the message above the button can then cover no field in use.
            onNodeWithTag("profile.maxWind").assertIsFocused()
            onNodeWithTag("profile.save").performClick()
            onNodeWithTag("profile.maxWind").assertIsNotFocused()
        }

    @Test
    fun `a window too short for a button of its own keeps the button at the end of the form`() =
        // A phone on its side with the keyboard up: under the title there is less room than the button's share.
        runSkikoComposeUiTest(size = Size(PHONE_SIZE.height, 600f), density = PHONE_DENSITY) {
            show(ProfilePreviewData.edited)

            val window = onRoot().fetchSemanticsNode().boundsInRoot
            val form = onNodeWithTag("profile.form").fetchSemanticsNode().boundsInRoot
            assertEquals(window.bottom, form.bottom, 0.5f)
            onNodeWithTag("profile.save").assertIsNotDisplayed()
            onNodeWithTag("profile.save").performScrollTo().assertIsDisplayed().performClick()

            assertEquals(listOf<ProfileIntent>(ProfileIntent.Save), intents)
        }

    @Test
    fun `while a save runs the button stays and says it is not available and ignores taps`() =
        runComposeUiTest {
            // The old weight typed back while the save runs: nothing differs any more, and the save still has its button.
            val saving = ProfileReducer.reduce(ProfilePreviewData.saving, ProfileResult.Edited(ProfileEdit.Weight("80")))
            assertFalse(saving.hasChanges)
            show(saving)

            onNodeWithTag("profile.save").assertIsDisplayed().assertIsNotEnabled().performClick()

            assertEquals(emptyList(), intents)
        }

    @Test
    fun `the tab saves only after a change and says why a save failed`() =
        runComposeUiTest {
            var state by mutableStateOf(ProfilePreviewData.saved)
            setContent { PursuitOfWindTheme(darkTheme = false) { ProfileScreen(state = state, mode = ProfileMode.TAB, onIntent = {}) } }

            onNode(isHeading() and hasText("Profile")).assertIsDisplayed()
            // Nothing to save: no button.
            onNodeWithTag("profile.save").assertDoesNotExist()
            state = ProfilePreviewData.edited
            onNodeWithTag("profile.save").assertIsDisplayed().assert(hasText("Save")).assertIsEnabled()
            state = ProfilePreviewData.saveFailed
            onNodeWithTag("profile.saveError").assertIsDisplayed().assert(hasText("No connection. Check your internet and try again."))
            onNodeWithTag("profile.save").assertIsDisplayed()
            state = ProfilePreviewData.saved
            onNodeWithTag("profile.save").assertDoesNotExist()
        }

    @Test
    fun `more settings open and their steppers send which way they move`() =
        runComposeUiTest {
            show(ProfilePreviewData.saved)

            onNodeWithTag("profile.more").performScrollTo().assert(hasText("More settings")).performClick()
            onNodeWithContentDescription("Longer session").performScrollTo().performClick()
            onNodeWithContentDescription("Shorter drive").performScrollTo().performClick()

            assertEquals(listOf(ProfileEdit.MinSession(Step.UP), ProfileEdit.MaxDrive(Step.DOWN)), edits())
            onNodeWithTag("profile.minSession").assert(hasAnyDescendant(hasText("2 h")))
        }

    @Test
    fun `riding hours read as times and their steppers send which way they move`() =
        runComposeUiTest {
            show(ProfilePreviewData.saved)

            onNodeWithTag("profile.more").performScrollTo().performClick()
            onNodeWithTag("profile.ridingFrom").performScrollTo().assert(hasAnyDescendant(hasText("Ride from")))
            onNodeWithTag("profile.ridingFrom").assert(hasAnyDescendant(hasText("09:00")))
            onNodeWithTag("profile.ridingTo").assert(hasAnyDescendant(hasText("Ride until"))).assert(hasAnyDescendant(hasText("21:00")))
            onNodeWithContentDescription("Start riding later").performScrollTo().performClick()
            onNodeWithContentDescription("Finish riding earlier").performScrollTo().performClick()

            assertEquals(listOf(ProfileEdit.RidingFrom(Step.UP), ProfileEdit.RidingTo(Step.DOWN)), edits())
        }

    @Test
    fun `a stepper at the limit of the server cannot go further`() =
        runComposeUiTest {
            show(ProfilePreviewData.saved.copy(maxDrive = ProfileLimits.MAX_DRIVE_STEPS.stepper(0)))

            onNodeWithTag("profile.more").performScrollTo().performClick()
            onNodeWithContentDescription("Shorter drive").performScrollTo().assertIsNotEnabled()
            onNodeWithContentDescription("Longer drive").assertIsEnabled()
        }

    @Test
    fun `text fields start over when the form is rewritten from outside`() =
        runComposeUiTest {
            var state by mutableStateOf(ProfilePreviewData.empty)
            setContent { PursuitOfWindTheme(darkTheme = false) { ProfileScreen(state = state, mode = ProfileMode.SET_UP, onIntent = {}) } }

            onNodeWithTag("profile.weight").performTextInput("7")
            onNodeWithTag("profile.weight").assert(hasText("7"))
            // Same version: typing is kept even though this state does not have it yet.
            state = state.copy(form = state.form.copy(weightKg = ""))
            onNodeWithTag("profile.weight").assert(hasText("7"))
            state = ProfilePreviewData.saved.copy(formVersion = state.formVersion + 1)
            onNodeWithTag("profile.weight").assert(hasText("80"))
        }

    @Test
    fun `every language is offered by its own name and a tap picks it`() =
        runComposeUiTest {
            show(ProfilePreviewData.saved)

            onNodeWithTag("profile.language.SYSTEM")
                .performScrollTo()
                .assert(hasText("As on the phone"))
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
                .assertIsSelected()
            onNodeWithTag("profile.language.ENGLISH").assert(hasText("English"))
            onNodeWithTag("profile.language.RUSSIAN").assert(hasText("Русский")).performClick()

            assertEquals(listOf<ProfileIntent>(ProfileIntent.ChooseLanguage(AppLanguage.RUSSIAN)), intents)
        }

    @Test
    fun `russian speakers get the form in russian`() =
        runComposeUiTest {
            Locale.setDefault(Locale.forLanguageTag("ru"))
            show(ProfilePreviewData.empty, mode = ProfileMode.SET_UP)

            onNode(isHeading() and hasText("О тебе")).assertIsDisplayed()
            onNodeWithTag("profile.level.INTERMEDIATE").performScrollTo().assert(hasText("Средний"))
            onNodeWithTag("profile.kite.9").performScrollTo().assert(hasText("9 м²"))
            onNodeWithTag("profile.save").assert(hasText("Продолжить"))
        }

    @Test
    fun `rental kites are a switch in the kites section and a tap sends the choice`() =
        runComposeUiTest {
            show(ProfilePreviewData.saved)

            onNode(isHeading() and hasText("Your kites")).performScrollTo().assertIsDisplayed()
            onNodeWithTag("profile.rental")
                .performScrollTo()
                .assert(hasText("I rent kites"))
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
                .assertIsOff()
                .performClick()
            onNodeWithTag("profile.kite.9").performScrollTo().assertIsDisplayed()
            onNodeWithTag("profile.rental.hint").assertDoesNotExist()

            assertEquals(listOf<ProfileIntent>(ProfileIntent.SetRentalKites(on = true)), intents)
        }

    @Test
    fun `while rental kites are on the chips give way to one line and a tap turns it off`() =
        runComposeUiTest {
            show(ProfilePreviewData.rental)

            onNodeWithTag("profile.rental").performScrollTo().assertIsOn()
            onNodeWithTag("profile.rental.hint")
                .performScrollTo()
                .assert(hasText("The common sizes from 5 to 17 m² all count as available", substring = true))
            for (kite in ProfilePreviewData.rental.kites) {
                onNodeWithTag("profile.kite.${formatKiteSize(kite.sizeM2)}").assertDoesNotExist()
            }
            onNodeWithTag("profile.rental").performClick()

            assertEquals(listOf<ProfileIntent>(ProfileIntent.SetRentalKites(on = false)), intents)
        }

    @Test
    fun `rental kites speak Russian`() =
        runComposeUiTest {
            Locale.setDefault(Locale.forLanguageTag("ru"))
            show(ProfilePreviewData.rental)

            onNodeWithTag("profile.rental").performScrollTo().assert(hasText("Беру в аренду"))
            onNodeWithTag("profile.rental.hint")
                .performScrollTo()
                .assert(hasText("Считаем, что есть все ходовые размеры от 5 до 17 м²", substring = true))
        }

    @Test
    fun `rental kites fit at twice the font size on a phone`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(ProfilePreviewData.rental, fontScale = 2f)

            val fit = checkTexts()

            assertTrue("I rent kites" in fit.checked, "The switch was never measured: ${fit.checked}")
            assertEquals(emptySet(), fit.cutOff)
        }

    @Test
    fun `the alerts are a switch named by its row and a tap asks to turn them on`() =
        runComposeUiTest {
            show(ProfilePreviewData.saved)

            onNode(isHeading() and hasText("Notifications")).performScrollTo().assertIsDisplayed()
            onNodeWithTag("profile.alerts")
                .performScrollTo()
                .assert(hasText("Tell me about a new window worth the drive"))
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
                .assertIsOff()
                .performClick()
            onNodeWithTag("profile.alerts.blocked").assertDoesNotExist()

            assertEquals(listOf<ProfileIntent>(ProfileIntent.SetAlerts(on = true)), intents)
        }

    @Test
    fun `alerts that are on show as on and a tap turns them off`() =
        runComposeUiTest {
            show(ProfilePreviewData.alertsOn)

            onNodeWithTag("profile.alerts").performScrollTo().assertIsOn().performClick()

            assertEquals(listOf<ProfileIntent>(ProfileIntent.SetAlerts(on = false)), intents)
        }

    @Test
    fun `alerts the system blocks say so and lead to its settings`() =
        runComposeUiTest {
            show(ProfilePreviewData.alertsBlocked)

            onNodeWithTag("profile.alerts").performScrollTo().assertIsOn()
            onNodeWithTag("profile.alerts.blocked")
                .performScrollTo()
                .assert(hasText("Notifications from this app are turned off in the phone’s settings."))
            onNodeWithTag("profile.alerts.settings").performScrollTo().assert(hasText("Open settings")).performClick()

            assertEquals(listOf<ProfileIntent>(ProfileIntent.OpenNotificationSettings), intents)
        }

    @Test
    fun `alerts the system blocks are taken back with a tap on the switch`() =
        runComposeUiTest {
            show(ProfilePreviewData.alertsBlocked)

            onNodeWithTag("profile.alerts").performScrollTo().performClick()

            assertEquals(listOf<ProfileIntent>(ProfileIntent.SetAlerts(on = false)), intents)
        }

    @Test
    fun `a device that cannot check in the background is not offered the alerts`() =
        runComposeUiTest {
            show(ProfilePreviewData.saved, alertsOffered = false)

            onNodeWithTag("profile.alerts").assertDoesNotExist()
            onNodeWithTag("profile.language.SYSTEM").performScrollTo().assertIsDisplayed()
        }

    @Test
    fun `the alerts speak Russian`() =
        runComposeUiTest {
            Locale.setDefault(Locale.forLanguageTag("ru"))
            show(ProfilePreviewData.alertsBlocked)

            onNodeWithTag("profile.alerts")
                .performScrollTo()
                .assert(hasText("Сообщать о новом окне, ради которого стоит ехать"))
            onNodeWithTag("profile.alerts.settings").performScrollTo().assert(hasText("Открыть настройки"))
        }

    @Test
    fun `the blocked alerts fit at twice the font size on a phone`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(ProfilePreviewData.alertsBlocked, fontScale = 2f)

            val fit = checkTexts()

            assertTrue("Open settings" in fit.checked, "The alerts were never measured: ${fit.checked}")
            assertEquals(emptySet(), fit.cutOff)
        }

    @Test
    fun `no text is cut off at twice the font size on a phone`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(ProfilePreviewData.invalid, fontScale = 2f)

            val fit = checkTexts()

            assertTrue("Must be above your lowest wind" in fit.checked, "The bottom of the form was never measured: ${fit.checked}")
            assertEquals(emptySet(), fit.cutOff)
        }

    /** The screen with the state moving as the view model would move it for the dialog's intents. */
    private fun ComposeUiTest.showWithDialogLoop(from: ProfileState = ProfilePreviewData.saved) {
        var state by mutableStateOf(from)
        setContent {
            PursuitOfWindTheme(darkTheme = false) {
                ProfileScreen(
                    state = state,
                    mode = ProfileMode.TAB,
                    onIntent = { intent ->
                        intents += intent
                        when (intent) {
                            ProfileIntent.AskToDeleteAccount -> state = ProfileReducer.reduce(state, ProfileResult.DeleteAsked)
                            ProfileIntent.DismissDeleteDialog -> state = ProfileReducer.reduce(state, ProfileResult.DeleteDismissed)
                            else -> Unit
                        }
                    },
                    deletionOffered = true,
                )
            }
        }
    }

    @Test
    fun `the tab ends with a quiet Delete account button that asks, and onboarding has none`() =
        runComposeUiTest {
            showWithDialogLoop()

            onNodeWithTag("profile.delete")
                .performScrollTo()
                .assertIsDisplayed()
                .assert(hasText("Delete account"))
                .assertIsEnabled()
            onNodeWithTag("profile.deleteDialog").assertDoesNotExist()
            onNodeWithTag("profile.delete").performClick()

            assertEquals(listOf<ProfileIntent>(ProfileIntent.AskToDeleteAccount), intents)
        }

    @Test
    fun `the tab opens the privacy policy from right above Delete account, and onboarding does not have it`() =
        runComposeUiTest {
            var mode by mutableStateOf(ProfileMode.TAB)
            setContent {
                PursuitOfWindTheme(darkTheme = false) {
                    ProfileScreen(
                        state = ProfilePreviewData.saved,
                        mode = mode,
                        onIntent = { intents += it },
                        onOpenPrivacyPolicy = { policyOpened++ },
                        deletionOffered = true,
                    )
                }
            }

            onNodeWithTag("profile.privacy").performScrollTo().assert(hasText("Privacy policy")).performClick()
            assertEquals(1, policyOpened)
            assertEquals(emptyList(), intents)
            val policy = onNodeWithTag("profile.privacy").getUnclippedBoundsInRoot()
            val delete = onNodeWithTag("profile.delete").getUnclippedBoundsInRoot()
            assertTrue(policy.bottom <= delete.top, "The policy $policy is not above the deletion $delete")

            mode = ProfileMode.SET_UP
            onNodeWithTag("profile.privacy").assertDoesNotExist()
        }

    @Test
    fun `onboarding has no way to delete an account`() =
        runComposeUiTest {
            show(ProfilePreviewData.empty, mode = ProfileMode.SET_UP)

            onNodeWithTag("profile.save").assertIsDisplayed()
            onNodeWithTag("profile.delete").assertDoesNotExist()
            onNodeWithText("Delete account").assertDoesNotExist()
        }

    @Test
    fun `while deleting is switched off the tab has no Delete account and shows no dialog`() =
        runComposeUiTest {
            // Also what a caller gets that does not say whether to offer it.
            setContent {
                PursuitOfWindTheme(darkTheme = false) { ProfileScreen(ProfilePreviewData.deleteAsked, ProfileMode.TAB, onIntent = {}) }
            }

            onNodeWithTag("profile.form").assertIsDisplayed()
            onNodeWithTag("profile.delete").assertDoesNotExist()
            onNodeWithText("Delete account").assertDoesNotExist()
            onNodeWithTag("profile.deleteDialog").assertDoesNotExist()
        }

    @Test
    fun `the dialog opens with what goes, cancel closes it and Delete sends the confirmation`() =
        runComposeUiTest {
            showWithDialogLoop()

            onNodeWithTag("profile.delete").performScrollTo().performClick()
            onNodeWithTag("profile.deleteDialog").assertIsDisplayed()
            onNodeWithText("Delete account?").assertIsDisplayed()
            onNodeWithTag("profile.deleteDialog.body")
                .assert(
                    hasText(
                        "Your profile, your spots and notification settings will be deleted for good.",
                    ),
                )
            onNodeWithTag("profile.deleteDialog.error").assertDoesNotExist()
            onNodeWithTag("profile.deleteDialog.confirm").assert(hasText("Delete")).assertIsEnabled()

            onNodeWithTag("profile.deleteDialog.cancel").assert(hasText("Cancel")).performClick()
            onNodeWithTag("profile.deleteDialog").assertDoesNotExist()

            onNodeWithTag("profile.delete").performScrollTo().performClick()
            onNodeWithTag("profile.deleteDialog.confirm").performClick()
            assertEquals(
                listOf(
                    ProfileIntent.AskToDeleteAccount,
                    ProfileIntent.DismissDeleteDialog,
                    ProfileIntent.AskToDeleteAccount,
                    ProfileIntent.ConfirmDeleteAccount,
                ),
                intents,
            )
        }

    @Test
    fun `while deleting the Delete button shows progress and nothing in the dialog can be pressed`() =
        runComposeUiTest {
            show(ProfilePreviewData.deleting)

            onNodeWithTag("profile.deleteDialog.progress").assertIsDisplayed()
            onNodeWithTag("profile.deleteDialog.confirm")
                .assertIsNotEnabled()
                .assert(hasContentDescription("Delete"))
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Deleting…"))
            onNodeWithTag("profile.deleteDialog.cancel").assertIsNotEnabled()
            onNodeWithTag("profile.deleteDialog.error").assertDoesNotExist()
        }

    @Test
    fun `a failure shows in the dialog and the buttons are back`() =
        runComposeUiTest {
            show(ProfilePreviewData.deleteFailed)

            onNodeWithTag("profile.deleteDialog.error")
                .assertIsDisplayed()
                .assert(hasText("Couldn’t delete the account. Try again later."))
            onNodeWithTag("profile.deleteDialog.progress").assertDoesNotExist()
            onNodeWithTag("profile.deleteDialog.confirm").assertIsEnabled().assert(hasText("Delete")).performClick()
            onNodeWithTag("profile.deleteDialog.cancel").assertIsEnabled()
            assertEquals(listOf<ProfileIntent>(ProfileIntent.ConfirmDeleteAccount), intents)
        }

    @Test
    fun `Delete waits while a save is running`() =
        runComposeUiTest {
            show(ProfilePreviewData.deleteAsked.copy(saving = true))

            onNodeWithTag("profile.deleteDialog.confirm").assertIsNotEnabled()
            onNodeWithTag("profile.deleteDialog.cancel").assertIsEnabled()
        }

    @Test
    fun `the button and the dialog speak Russian`() =
        runComposeUiTest {
            Locale.setDefault(Locale.forLanguageTag("ru"))
            show(ProfilePreviewData.deleteFailed)

            onNodeWithText("Удалить аккаунт?").assertIsDisplayed()
            onNodeWithTag("profile.deleteDialog.body")
                .assert(
                    hasText(
                        "Профиль, твои споты и настройки уведомлений будут удалены навсегда.",
                    ),
                )
            onNodeWithTag("profile.deleteDialog.error").assert(hasText("Не удалось удалить. Попробуй позже."))
            onNodeWithTag("profile.deleteDialog.confirm").assert(hasText("Удалить"))
            onNodeWithTag("profile.deleteDialog.cancel").assert(hasText("Отмена"))
        }

    @Test
    fun `the Russian button names itself`() =
        runComposeUiTest {
            Locale.setDefault(Locale.forLanguageTag("ru"))
            show(ProfilePreviewData.saved)

            onNodeWithTag("profile.delete").performScrollTo().assert(hasText("Удалить аккаунт"))
        }

    @Test
    fun `the dialog with every line fits at twice the font size on a phone`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(ProfilePreviewData.deleteAsked, fontScale = 2f)

            // The dialog is a root of its own, which checkTexts does not take; its texts are looked at one by one.
            listOf("body", "confirm", "cancel").forEach { part ->
                val node = onNodeWithTag("profile.deleteDialog.$part", useUnmergedTree = true).assertIsDisplayed().fetchSemanticsNode()
                val layouts = mutableListOf<TextLayoutResult>()
                node.config
                    .getOrNull(SemanticsActions.GetTextLayoutResult)
                    ?.action
                    ?.invoke(layouts)
                assertTrue(layouts.none { it.didOverflowHeight }, "$part is cut off")
                assertTrue(node.boundsInRoot.left >= 0f && node.boundsInRoot.right <= 1080f, "$part leaves the screen")
            }
        }

    @Test
    fun `the button fits at twice the font size on a phone`() =
        runSkikoComposeUiTest(size = PHONE_SIZE, density = PHONE_DENSITY) {
            show(ProfilePreviewData.saved, fontScale = 2f)
            onNodeWithTag("profile.delete").performScrollTo()

            val fit = checkTexts()

            assertTrue("Delete account" in fit.checked, "The button was never measured: ${fit.checked}")
            assertEquals(emptySet(), fit.cutOff)
        }
}
