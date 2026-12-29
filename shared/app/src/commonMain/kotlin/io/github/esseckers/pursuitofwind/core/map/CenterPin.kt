package io.github.esseckers.pursuitofwind.core.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp

/**
 * The pin that stands still while the rider moves the map under it. Its tip is at the middle of the part of the map the
 * screen leaves free ([covered] is the rest), which is where the map's camera looks ([MapCamera.view]). It takes no
 * touches: they go through to the map. Decorative: what it stands on is said in words by the screen. The base map is
 * light, or dark in a small picture in the dark theme; a white outline stands out on both.
 */
@Composable
internal fun BoxScope.CenterPin(
    covered: PaddingValues,
    modifier: Modifier = Modifier,
) {
    val color = MaterialTheme.colorScheme.primary
    Box(modifier = Modifier.matchParentSize().padding(covered), contentAlignment = Alignment.Center) {
        // The canvas is centred, so half its height up puts its bottom edge, the tip, in the middle.
        Canvas(modifier = Modifier.offset(y = -PIN_HEIGHT / 2).then(modifier).requiredSize(PIN_WIDTH, PIN_HEIGHT)) { drawPin(color) }
    }
}

/** A drop upside down with its tip in the middle of the bottom edge, and a shadow under the tip. */
private fun DrawScope.drawPin(color: Color) {
    val shadow = Size(size.width / 2, size.width * SHADOW_HEIGHT)
    drawOval(Color.Black.copy(alpha = SHADOW_ALPHA), Offset(center.x - shadow.width / 2, size.height - shadow.height / 2), shadow)
    val radius = size.width / 2
    val drop =
        Path().apply {
            moveTo(center.x, size.height)
            cubicTo(center.x - radius * TIP_SPREAD, size.height - radius, 0f, radius * 2, 0f, radius)
            arcTo(Rect(Offset(radius, radius), radius), startAngleDegrees = 180f, sweepAngleDegrees = 180f, forceMoveTo = false)
            cubicTo(size.width, radius * 2, center.x + radius * TIP_SPREAD, size.height - radius, center.x, size.height)
            close()
        }
    drawPath(drop, Color.White, style = Stroke(width = OUTLINE.toPx() * 2, join = StrokeJoin.Round))
    drawPath(drop, color)
    drawCircle(Color.White, radius = radius * HOLE, center = Offset(center.x, radius))
}

private val PIN_WIDTH = 32.dp
private val PIN_HEIGHT = 44.dp
private val OUTLINE = 2.dp
private const val SHADOW_ALPHA = 0.3f

/** In widths of the pin. */
private const val SHADOW_HEIGHT = 0.17f

/** How wide the drop is just above its tip, and how wide the hole in its head, in radii of the head. */
private const val TIP_SPREAD = 0.35f
private const val HOLE = 0.36f
