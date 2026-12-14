package io.github.esseckers.pursuitofwind.feature.profile.presentation.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Sizes
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Spacing
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.action_cancel
import io.github.esseckers.pursuitofwind.core.resources.action_delete
import io.github.esseckers.pursuitofwind.core.resources.profile_delete_account
import io.github.esseckers.pursuitofwind.core.resources.profile_delete_body
import io.github.esseckers.pursuitofwind.core.resources.profile_delete_crew
import io.github.esseckers.pursuitofwind.core.resources.profile_delete_failed
import io.github.esseckers.pursuitofwind.core.resources.profile_delete_running
import io.github.esseckers.pursuitofwind.core.resources.profile_delete_title
import io.github.esseckers.pursuitofwind.feature.profile.presentation.model.AccountDeletionUi
import org.jetbrains.compose.resources.stringResource

/**
 * The quietest control of the Profile tab, below everything else: a text button, with the error color of the theme for
 * the label as the one hint that it cannot be taken back. It only asks; the dialog confirms.
 */
@Composable
internal fun DeleteAccountButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TextButton(
        onClick = onClick,
        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
        modifier = modifier.testTag("profile.delete"),
    ) {
        Text(text = stringResource(Res.string.profile_delete_account), style = MaterialTheme.typography.labelLarge)
    }
}

/**
 * "Delete account?" with what goes and its two buttons. While [AccountDeletionUi.deleting] the "Delete" button shows
 * progress, "Cancel" is off and the dialog cannot be dismissed. A failure shows as a line in the dialog (a snackbar
 * would sit behind it) and the buttons are back. "Delete" waits while [saving], so a save on its way never ends after
 * the deletion. The text scrolls when a large font does not leave room for it.
 */
@Composable
internal fun DeleteAccountDialog(
    deletion: AccountDeletionUi,
    saving: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = { if (!deletion.deleting) onDismiss() },
        title = { Text(stringResource(Res.string.profile_delete_title)) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Spacing.s),
            ) {
                Text(text = stringResource(Res.string.profile_delete_body), modifier = Modifier.testTag("profile.deleteDialog.body"))
                if (deletion.mentionsCrew) {
                    Text(text = stringResource(Res.string.profile_delete_crew), modifier = Modifier.testTag("profile.deleteDialog.crew"))
                }
                if (deletion.failed) {
                    Text(
                        text = stringResource(Res.string.profile_delete_failed),
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.testTag("profile.deleteDialog.error"),
                    )
                }
            }
        },
        confirmButton = {
            val confirmLabel = stringResource(Res.string.action_delete)
            val runningLabel = stringResource(Res.string.profile_delete_running)
            // Named even while it only shows progress, which a screen reader hears as the button's state.
            TextButton(
                onClick = onConfirm,
                enabled = !deletion.deleting && !saving,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier =
                    Modifier
                        .semantics {
                            contentDescription = confirmLabel
                            if (deletion.deleting) stateDescription = runningLabel
                        }.testTag("profile.deleteDialog.confirm"),
            ) {
                if (deletion.deleting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(Sizes.iconSmall).testTag("profile.deleteDialog.progress"),
                        color = MaterialTheme.colorScheme.error,
                        strokeWidth = Sizes.progressStroke,
                    )
                } else {
                    Text(confirmLabel)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !deletion.deleting, modifier = Modifier.testTag("profile.deleteDialog.cancel")) {
                Text(stringResource(Res.string.action_cancel))
            }
        },
        modifier = Modifier.testTag("profile.deleteDialog"),
    )
}
