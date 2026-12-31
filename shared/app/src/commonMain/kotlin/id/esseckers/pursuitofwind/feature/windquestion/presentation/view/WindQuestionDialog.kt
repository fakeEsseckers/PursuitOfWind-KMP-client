package id.esseckers.pursuitofwind.feature.windquestion.presentation.view

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import id.esseckers.pursuitofwind.core.designsystem.theme.Spacing
import id.esseckers.pursuitofwind.core.resources.Res
import id.esseckers.pursuitofwind.core.resources.wind_answer_as_forecast
import id.esseckers.pursuitofwind.core.resources.wind_answer_did_not_ride
import id.esseckers.pursuitofwind.core.resources.wind_answer_stronger
import id.esseckers.pursuitofwind.core.resources.wind_answer_weaker
import id.esseckers.pursuitofwind.core.resources.wind_question_body
import id.esseckers.pursuitofwind.core.resources.wind_question_title
import id.esseckers.pursuitofwind.core.ui.dayLabel
import id.esseckers.pursuitofwind.core.ui.windRangeText
import id.esseckers.pursuitofwind.data.model.WindAnswer
import id.esseckers.pursuitofwind.feature.windquestion.presentation.model.WindQuestionIntent
import id.esseckers.pursuitofwind.feature.windquestion.presentation.model.WindQuestionUi
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * "How was the wind?", with the session it is about and one button per answer. A tap outside or back puts it off. The
 * content scrolls, so every answer can be reached with large text on a small screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun WindQuestionDialog(
    question: WindQuestionUi,
    onIntent: (WindQuestionIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    BasicAlertDialog(onDismissRequest = { onIntent(WindQuestionIntent.Later) }, modifier = modifier.testTag("windquestion")) {
        Surface(
            shape = AlertDialogDefaults.shape,
            color = AlertDialogDefaults.containerColor,
            tonalElevation = AlertDialogDefaults.TonalElevation,
        ) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(Spacing.l),
                verticalArrangement = Arrangement.spacedBy(Spacing.m),
            ) {
                Text(
                    text = stringResource(Res.string.wind_question_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = AlertDialogDefaults.titleContentColor,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = question.body(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = AlertDialogDefaults.textContentColor,
                    modifier = Modifier.testTag("windquestion.body"),
                )
                Answers(onAnswer = { onIntent(WindQuestionIntent.Answer(it)) })
            }
        }
    }
}

@Composable
private fun WindQuestionUi.body(): String =
    stringResource(
        Res.string.wind_question_body,
        spotName,
        dayLabel(day, inSentence = true),
        hours.toString(),
        windRangeText(windLow, windHigh, windUnit),
    )

@Composable
private fun Answers(onAnswer: (WindAnswer) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        for (answer in WindAnswer.entries) {
            val modifier = Modifier.fillMaxWidth().testTag("windquestion.${answer.name.lowercase()}")
            val label = stringResource(answer.label())
            // The three that say something about the wind stand out from the one that does not.
            if (answer == WindAnswer.DID_NOT_RIDE) {
                TextButton(onClick = { onAnswer(answer) }, modifier = modifier) { Text(label) }
            } else {
                FilledTonalButton(onClick = { onAnswer(answer) }, modifier = modifier) { Text(label) }
            }
        }
    }
}

private fun WindAnswer.label(): StringResource =
    when (this) {
        WindAnswer.AS_FORECAST -> Res.string.wind_answer_as_forecast
        WindAnswer.WEAKER -> Res.string.wind_answer_weaker
        WindAnswer.STRONGER -> Res.string.wind_answer_stronger
        WindAnswer.DID_NOT_RIDE -> Res.string.wind_answer_did_not_ride
    }
