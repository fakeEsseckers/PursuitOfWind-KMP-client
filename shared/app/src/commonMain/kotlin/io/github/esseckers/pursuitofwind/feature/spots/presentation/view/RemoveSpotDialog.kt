package io.github.esseckers.pursuitofwind.feature.spots.presentation.view

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.action_cancel
import io.github.esseckers.pursuitofwind.core.resources.action_delete
import io.github.esseckers.pursuitofwind.core.resources.my_spots_delete_body
import io.github.esseckers.pursuitofwind.core.resources.my_spots_delete_title
import org.jetbrains.compose.resources.stringResource

/** Asks before the spot called [name] is deleted. */
@Composable
internal fun RemoveSpotDialog(
    name: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.my_spots_delete_title, name)) },
        text = { Text(stringResource(Res.string.my_spots_delete_body)) },
        confirmButton = {
            TextButton(
                onClick = onConfirm,
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.testTag("myspots.removeDialog.confirm"),
            ) { Text(stringResource(Res.string.action_delete)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("myspots.removeDialog.cancel")) {
                Text(stringResource(Res.string.action_cancel))
            }
        },
        modifier = Modifier.testTag("myspots.removeDialog"),
    )
}
