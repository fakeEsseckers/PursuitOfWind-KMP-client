package id.esseckers.pursuitofwind.core.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.esseckers.pursuitofwind.core.resources.Res
import id.esseckers.pursuitofwind.core.resources.map_wind
import id.esseckers.pursuitofwind.core.resources.map_wind_at
import id.esseckers.pursuitofwind.core.resources.map_wind_now
import id.esseckers.pursuitofwind.core.ui.Compass
import id.esseckers.pursuitofwind.core.ui.compassWords
import id.esseckers.pursuitofwind.core.ui.rounded
import id.esseckers.pursuitofwind.core.ui.windText
import id.esseckers.pursuitofwind.data.model.WindUnit
import id.esseckers.pursuitofwind.engine.model.Bearing
import id.esseckers.pursuitofwind.engine.model.WindSpeed
import org.jetbrains.compose.resources.stringResource

/**
 * The wind a [MapPreview] shows over its place: it blows [from] there at [speed], the mean of the hour. The rider reads
 * it in their [unit], after the [time] of the hour at the spot; without one it is the wind now.
 */
internal data class MapWindUi(
    val from: Bearing,
    val speed: WindSpeed,
    val unit: WindUnit,
    val time: String? = null,
)

/**
 * [wind] in words, in a corner of its map: `16:00, 21 kn from the west`, or `21 kn from the west` for the wind now. One
 * line, in smaller letters when a large font leaves no room for it: a second one would cover the middle of the map.
 */
@Composable
internal fun WindLabel(
    wind: MapWindUi,
    modifier: Modifier = Modifier,
) {
    val words =
        stringResource(
            Res.string.map_wind,
            windText(wind.speed.rounded(wind.unit), wind.unit),
            stringResource(compassWords(Compass.of(wind.from.degrees))),
        )
    // Said aloud, the wind now needs the word; on the map the streams beside it say so.
    val (text, spoken) =
        when (wind.time) {
            null -> words.replaceFirstChar { it.uppercase() } to stringResource(Res.string.map_wind_now, words)
            else -> stringResource(Res.string.map_wind_at, wind.time, words).let { it to it }
        }
    val style = MaterialTheme.typography.labelMedium
    Text(
        text = text,
        style = style,
        maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = SMALLEST_FONT, maxFontSize = style.fontSize, stepSize = FONT_STEP),
        color = MaterialTheme.colorScheme.onSurface,
        modifier =
            modifier
                .background(MaterialTheme.colorScheme.surface.copy(alpha = LABEL_OPACITY), MaterialTheme.shapes.small)
                .padding(horizontal = 8.dp, vertical = LABEL_PADDING)
                .semantics { contentDescription = spoken },
    )
}

/** How tall a [WindLabel] is, at the rider's font size. */
@Composable
internal fun windLabelHeight(): Dp = lineHeight(MaterialTheme.typography.labelMedium) + LABEL_PADDING * 2

private val LABEL_PADDING = 4.dp

/** Dense enough to read over streets and names. */
private const val LABEL_OPACITY = 0.9f

/** Before the font scale, which makes them larger again wherever they are needed. */
private val SMALLEST_FONT = 7.sp
private val FONT_STEP = 0.5.sp
