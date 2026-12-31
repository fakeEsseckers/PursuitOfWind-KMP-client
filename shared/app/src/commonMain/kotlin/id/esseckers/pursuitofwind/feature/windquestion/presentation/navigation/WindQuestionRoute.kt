package id.esseckers.pursuitofwind.feature.windquestion.presentation.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.esseckers.pursuitofwind.feature.windquestion.presentation.view.WindQuestionDialog
import id.esseckers.pursuitofwind.feature.windquestion.presentation.viewmodel.WindQuestionViewModel

/**
 * Connects [WindQuestionDialog] to its [viewModel]. Belongs beside the app's screens, not in one: its [viewModel] looks for
 * a question when the app is opened, whatever screen that is on. The dialog shows while [visible], on the screen that is
 * the place for it, and waits otherwise.
 */
@Composable
internal fun WindQuestionRoute(
    viewModel: WindQuestionViewModel,
    visible: Boolean,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val question = state.question
    if (visible && question != null) WindQuestionDialog(question, onIntent = viewModel::onIntent)
}
