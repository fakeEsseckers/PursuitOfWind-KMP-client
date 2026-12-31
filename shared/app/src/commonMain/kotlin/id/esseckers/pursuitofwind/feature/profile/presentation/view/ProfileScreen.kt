package id.esseckers.pursuitofwind.feature.profile.presentation.view

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import id.esseckers.pursuitofwind.core.designsystem.component.AppSnackbarHost
import id.esseckers.pursuitofwind.core.designsystem.component.FloatingError
import id.esseckers.pursuitofwind.core.designsystem.component.FloatingPrimaryButton
import id.esseckers.pursuitofwind.core.designsystem.component.NavigationBarScrim
import id.esseckers.pursuitofwind.core.designsystem.component.ScreenTopBar
import id.esseckers.pursuitofwind.core.designsystem.component.TabTitle
import id.esseckers.pursuitofwind.core.designsystem.component.contentEndInsets
import id.esseckers.pursuitofwind.core.designsystem.component.screenInsets
import id.esseckers.pursuitofwind.core.designsystem.theme.Sizes
import id.esseckers.pursuitofwind.core.designsystem.theme.Spacing
import id.esseckers.pursuitofwind.core.resources.Res
import id.esseckers.pursuitofwind.core.resources.action_back
import id.esseckers.pursuitofwind.core.resources.action_continue
import id.esseckers.pursuitofwind.core.resources.action_save
import id.esseckers.pursuitofwind.core.resources.profile_fix_fields
import id.esseckers.pursuitofwind.core.resources.profile_privacy
import id.esseckers.pursuitofwind.core.resources.profile_setup_intro
import id.esseckers.pursuitofwind.core.resources.profile_setup_later
import id.esseckers.pursuitofwind.core.resources.profile_setup_title
import id.esseckers.pursuitofwind.core.resources.profile_title
import id.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileEdit
import id.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileIntent
import id.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileMode
import id.esseckers.pursuitofwind.feature.profile.presentation.model.ProfileState
import org.jetbrains.compose.resources.stringResource

/**
 * The rider's profile as a form: onboarding's "About you" ([ProfileMode.SET_UP], with back and "Continue") or the
 * Profile tab ([ProfileMode.TAB], saved in place, with "Delete account" at its end and the dialog that confirms it).
 * Onboarding asks only for what the first answer needs: the weight, the level and the kites. The rest has working
 * defaults and is in the tab. Stateless; `ProfileRoute` connects it to its ViewModel. The form's button floats over the
 * form and the keyboard, in reach wherever the form is scrolled to: "Continue" all through onboarding, "Save" in the tab
 * once there is something to save ([saveOffered]).
 * [snackbarHostState] shows the tab's "Profile saved". With [alertsOffered] false the form leaves out the alerts about
 * new session windows: this device cannot check for them while the app is closed. Only with [deletionOffered] does
 * the tab have "Delete account" and show its dialog; a caller that says nothing offers neither. [onOpenPrivacyPolicy]
 * opens the page that says what the app keeps about the rider, from the tab only.
 */
@Composable
internal fun ProfileScreen(
    state: ProfileState,
    mode: ProfileMode,
    onIntent: (ProfileIntent) -> Unit,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    onOpenPrivacyPolicy: () -> Unit = {},
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
    alertsOffered: Boolean = true,
    deletionOffered: Boolean = false,
) {
    // The account is deleted from the tab only, and only while the app offers it.
    val canDelete = deletionOffered && mode == ProfileMode.TAB
    Scaffold(
        modifier = modifier,
        topBar = {
            when (mode) {
                ProfileMode.SET_UP -> {
                    ScreenTopBar(
                        title = stringResource(Res.string.profile_setup_title),
                        backLabel = stringResource(Res.string.action_back),
                        onBack = onBack,
                    )
                }

                ProfileMode.TAB -> {
                    TabTitle(title = stringResource(Res.string.profile_title))
                }
            }
        },
        // Above the keyboard, where "Profile saved" would otherwise land while a field still has focus.
        snackbarHost = { AppSnackbarHost(snackbarHostState, modifier = Modifier.imePadding()) },
        contentWindowInsets = screenInsets(),
    ) { padding ->
        // Reading the saved profile takes a moment; an empty screen is calmer than a spinner that flashes.
        Box(modifier = Modifier.fillMaxSize()) {
            if (state.loading) {
                Box(modifier = Modifier.fillMaxSize().padding(padding).testTag("profile.loading"))
            } else {
                ProfileForm(state, mode, alertsOffered, canDelete, onIntent, onOpenPrivacyPolicy, modifier = Modifier.padding(padding))
            }
            NavigationBarScrim(modifier = Modifier.align(Alignment.BottomCenter))
        }
        state.deletion?.takeIf { canDelete }?.let { deletion ->
            DeleteAccountDialog(
                deletion = deletion,
                saving = state.saving,
                onConfirm = { onIntent(ProfileIntent.ConfirmDeleteAccount) },
                onDismiss = { onIntent(ProfileIntent.DismissDeleteDialog) },
            )
        }
    }
}

@Composable
private fun ProfileForm(
    state: ProfileState,
    mode: ProfileMode,
    alertsOffered: Boolean,
    canDelete: Boolean,
    onIntent: (ProfileIntent) -> Unit,
    onOpenPrivacyPolicy: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val focus = LocalFocusManager.current
    val onSave = {
        // The rider is done typing. What stopped the save is said above the button, over what a field could be hidden behind.
        focus.clearFocus()
        onIntent(ProfileIntent.Save)
    }
    val save: (@Composable (Modifier) -> Unit)? =
        if (saveOffered(state, mode)) ({ SaveArea(state, mode, onSave = onSave, modifier = it) }) else null
    BoxWithConstraints(modifier = modifier.fillMaxSize().imePadding()) {
        // A window too short for a button over the form (a phone on its side with the keyboard up) has it at the end of the
        // form instead, and all of its height for the form.
        val floating = save.takeIf { maxHeight >= MIN_HEIGHT_FOR_FLOATING_BUTTON }
        var buttonHeight by remember { mutableStateOf(BUTTON_ROOM) }
        // Room for the button is kept before it is there too: it comes with the first change, over the field being typed in.
        KeepFocusAbove(covered = maxOf(buttonHeight, BUTTON_ROOM).takeIf { maxHeight >= MIN_HEIGHT_FOR_FLOATING_BUTTON } ?: 0.dp) {
            Column(
                modifier =
                    Modifier
                        .widthIn(max = Sizes.contentMaxWidth)
                        .fillMaxSize()
                        .testTag("profile.form")
                        .verticalScroll(rememberScrollState())
                        .windowInsetsPadding(contentEndInsets())
                        .padding(Spacing.m)
                        // The last of the form can be scrolled out from behind the button.
                        .padding(bottom = if (floating == null) 0.dp else buttonHeight),
                verticalArrangement = Arrangement.spacedBy(Spacing.l),
            ) {
                if (mode == ProfileMode.SET_UP) {
                    Text(
                        text = stringResource(Res.string.profile_setup_intro),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                AboutTheRider(state, onIntent)
                when (mode) {
                    ProfileMode.SET_UP -> Hint(text = stringResource(Res.string.profile_setup_later))
                    ProfileMode.TAB -> Preferences(state, alertsOffered, onIntent)
                }
                if (floating == null) save?.invoke(Modifier)
                if (mode == ProfileMode.TAB) {
                    PrivacyPolicyButton(onClick = onOpenPrivacyPolicy, modifier = Modifier.align(Alignment.CenterHorizontally))
                }
                // The last thing in the tab, and not part of onboarding.
                if (canDelete) {
                    DeleteAccountButton(
                        onClick = { onIntent(ProfileIntent.AskToDeleteAccount) },
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                }
            }
        }
        val density = LocalDensity.current
        floating?.invoke(
            Modifier
                .align(Alignment.BottomCenter)
                .windowInsetsPadding(contentEndInsets())
                .onSizeChanged { buttonHeight = with(density) { it.height.toDp() } }
                .padding(start = Spacing.m, top = Spacing.s, end = Spacing.m, bottom = Spacing.m),
        )
    }
}

/**
 * Scrolls what takes focus in [content] clear of the [covered] strip at the bottom, where the button floats. Not while it
 * is being pressed: a mouse press moves the focus, and what it is on must not move away before the release.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun KeepFocusAbove(
    covered: Dp,
    content: @Composable () -> Unit,
) {
    val coveredPx = with(LocalDensity.current) { covered.toPx() }
    val pressed = remember { mutableStateOf(false) }
    val aboveTheButton =
        remember(coveredPx) {
            object : BringIntoViewSpec {
                override fun calculateScrollDistance(
                    offset: Float,
                    size: Float,
                    containerSize: Float,
                ): Float = super.calculateScrollDistance(offset, size, if (pressed.value) containerSize else containerSize - coveredPx)
            }
        }
    CompositionLocalProvider(LocalBringIntoViewSpec provides aboveTheButton) {
        Box(
            contentAlignment = Alignment.TopCenter,
            modifier =
                Modifier.fillMaxSize().pointerInput(Unit) {
                    awaitPointerEventScope {
                        while (true) {
                            pressed.value = awaitPointerEvent(PointerEventPass.Initial).changes.any { it.pressed }
                        }
                    }
                },
        ) { content() }
    }
}

/** Opens the page that says what the app keeps about the rider: as quiet as "Delete account" under it. */
@Composable
private fun PrivacyPolicyButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TextButton(onClick = onClick, modifier = modifier.testTag("profile.privacy")) {
        Text(text = stringResource(Res.string.profile_privacy), style = MaterialTheme.typography.labelLarge)
    }
}

/** What decides which wind works for the rider, one section under the other. */
@Composable
private fun AboutTheRider(
    state: ProfileState,
    onIntent: (ProfileIntent) -> Unit,
) {
    val onEdit: (ProfileEdit) -> Unit = { onIntent(ProfileIntent.Edit(it)) }
    WeightField(form = state.form, version = state.formVersion, errors = state.errors, onEdit = onEdit)
    LevelChoice(level = state.form.level, onEdit = onEdit)
    KiteChoices(
        kites = state.kites,
        rentalKites = state.rentalKites,
        onEdit = onEdit,
        onSetRentalKites = { onIntent(ProfileIntent.SetRentalKites(it)) },
    )
}

/** What works for most riders as it is: units, language, notifications and the settings folded away. */
@Composable
private fun Preferences(
    state: ProfileState,
    alertsOffered: Boolean,
    onIntent: (ProfileIntent) -> Unit,
) {
    val onEdit: (ProfileEdit) -> Unit = { onIntent(ProfileIntent.Edit(it)) }
    UnitChoice(unit = state.form.unit, onEdit = onEdit)
    LanguageChoice(language = state.language, onChoose = { onIntent(ProfileIntent.ChooseLanguage(it)) })
    if (alertsOffered) {
        AlertsChoice(
            alerts = state.alerts,
            onSet = { onIntent(ProfileIntent.SetAlerts(it)) },
            onOpenSettings = { onIntent(ProfileIntent.OpenNotificationSettings) },
        )
    }
    MoreSettings(
        form = state.form,
        ridingFrom = state.ridingFrom,
        ridingTo = state.ridingTo,
        minSession = state.minSession,
        maxDrive = state.maxDrive,
        version = state.formVersion,
        errors = state.errors,
        onEdit = onEdit,
    )
}

/**
 * Whether the form's button is there. Onboarding always moves on. In the tab there is nothing to save until something
 * changed, and a save that is running keeps its button to the end.
 */
private fun saveOffered(
    state: ProfileState,
    mode: ProfileMode,
): Boolean = mode == ProfileMode.SET_UP || state.hasChanges || state.saving

/**
 * The form's button. Where the window has the room it floats over the form with nothing behind it but the form itself,
 * which can be scrolled and pressed on both sides of it, and the keyboard lifts it. What stopped the last try is said
 * right above the button.
 */
@Composable
private fun SaveArea(
    state: ProfileState,
    mode: ProfileMode,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(Spacing.s),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        // The errors sit under their fields, which may be scrolled away from this button.
        if (state.errors.isNotEmpty()) FloatingError(text = stringResource(Res.string.profile_fix_fields), tag = "profile.fixFields")
        state.saveError?.let { FloatingError(text = stringResource(it), tag = "profile.saveError") }
        FloatingPrimaryButton(
            text = stringResource(if (mode == ProfileMode.SET_UP) Res.string.action_continue else Res.string.action_save),
            onClick = onSave,
            busy = state.saving,
            modifier = Modifier.testTag("profile.save"),
        )
    }
}

/**
 * The least height of the form's part of the window at which the button floats over the form: the button's block and a
 * field or two above it. A small phone held upright with the keyboard up still has more.
 */
private val MIN_HEIGHT_FOR_FLOATING_BUTTON = 200.dp

/** The floating button with the space around it, at the usual font size. */
private val BUTTON_ROOM = 80.dp
