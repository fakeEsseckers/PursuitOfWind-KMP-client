package id.esseckers.pursuitofwind.feature.windquestion.presentation.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import id.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme
import id.esseckers.pursuitofwind.core.ui.DayLabel
import id.esseckers.pursuitofwind.core.ui.TimeRange
import id.esseckers.pursuitofwind.data.model.PlannedSession
import id.esseckers.pursuitofwind.data.model.WindUnit
import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.engine.model.WindSpeed
import id.esseckers.pursuitofwind.feature.windquestion.presentation.model.WindQuestionUi
import id.esseckers.pursuitofwind.feature.windquestion.presentation.view.WindQuestionDialog
import kotlin.time.Instant

/** The question the previews and the screen tests show. */
internal val windQuestionPreview =
    WindQuestionUi(
        session =
            PlannedSession(
                spotId = SpotId("spt_0001"),
                start = Instant.parse("2026-07-18T11:00:00Z"),
                end = Instant.parse("2026-07-18T16:00:00Z"),
                windLow = WindSpeed.knots(16.0),
                windHigh = WindSpeed.knots(21.0),
                askAt = Instant.parse("2026-07-18T16:00:00Z"),
            ),
        spotName = "Nordstrand Bay",
        day = DayLabel.Today,
        hours = TimeRange("13:00", "18:00"),
        windLow = 16,
        windHigh = 21,
        windUnit = WindUnit.KNOTS,
    )

@Preview
@Composable
private fun WindQuestionLightPreview() = PursuitOfWindTheme(darkTheme = false) { WindQuestionDialog(windQuestionPreview, onIntent = {}) }

@Preview
@Composable
private fun WindQuestionDarkPreview() = PursuitOfWindTheme(darkTheme = true) { WindQuestionDialog(windQuestionPreview, onIntent = {}) }
