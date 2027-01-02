package id.esseckers.pursuitofwind.core.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The pin of a picture of a place, drawn over the map: the same dot as the pin of a map to move, which is its own layer. */
@Composable
internal fun PinDot(
    color: Color,
    outline: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.size((PIN_RADIUS + PIN_OUTLINE) * 2)) {
        drawCircle(outline)
        drawCircle(color, radius = PIN_RADIUS.toPx())
    }
}

internal val PIN_RADIUS: Dp = 9.dp
internal val PIN_OUTLINE: Dp = 2.dp
