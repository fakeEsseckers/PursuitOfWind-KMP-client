package io.github.esseckers.pursuitofwind.feature.spotpicker.presentation.view

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.unit.LayoutDirection
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Spacing

/**
 * The buttons that float over the list or the map: [done] at the bottom centre and [addSpot] at the bottom end, clear
 * of the navigation bar and the cutouts. Side by side the two share their bottom, so they sit on one line. Where
 * [addSpot] reaches into the centred [done] (a phone: the button carries its words), [done] moves aside just as far as
 * it takes to stay clear of it. When both do not fit in one row at all (a narrow phone, a large font, a long message
 * of a failed save over "Done"), [addSpot] sits above [done], at the end, so they never overlap. The whole is as tall as
 * what it takes, which the screen measures to keep the list and the map's panel clear of it.
 */
@Composable
internal fun FloatingButtons(
    done: (@Composable () -> Unit)?,
    addSpot: (@Composable () -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val gap = Spacing.s
    Layout(
        content = {
            if (done != null) Box(modifier = Modifier.layoutId(DONE)) { done() }
            if (addSpot != null) Box(modifier = Modifier.layoutId(ADD)) { addSpot() }
        },
        modifier =
            modifier
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                .padding(Spacing.m)
                .fillMaxWidth(),
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val doneItem = measurables.firstOrNull { it.layoutId == DONE }?.measure(loose)
        val addItem = measurables.firstOrNull { it.layoutId == ADD }?.measure(loose)
        val width = constraints.maxWidth
        val gapPx = gap.roundToPx()
        // One row holds both when there is room for the two and the gap between them.
        val beside = doneItem == null || addItem == null || doneItem.width + gapPx + addItem.width <= width
        val height = heightOf(doneItem?.height, addItem?.height, beside, gapPx)
        // What the add button and the gap take of the row's end, when "Done" shares the row with it.
        val reach = if (beside && addItem != null) addItem.width + gapPx else 0
        // `align` already takes the layout direction into account, so the items are placed at absolute positions.
        layout(width, height) {
            doneItem?.let { it.place(doneLeft(width, it.width, reach, layoutDirection), height - it.height) }
            addItem?.let {
                val top = if (beside) height - it.height else 0
                it.place(Alignment.End.align(it.width, width, layoutDirection), top)
            }
        }
    }
}

/** How tall the two are together: the taller one when they share a row ([beside]), one above the other otherwise. */
private fun heightOf(
    done: Int?,
    add: Int?,
    beside: Boolean,
    gap: Int,
): Int =
    when {
        done == null -> add ?: 0
        add == null -> done
        beside -> maxOf(done, add)
        else -> done + gap + add
    }

/**
 * Where "Done", [doneWidth] wide, starts in a row [width] wide: centred, unless the add button, which takes [reach]
 * of the row's end with its gap, reaches into it; then just as far towards the start as it takes to stay clear.
 */
private fun doneLeft(
    width: Int,
    doneWidth: Int,
    reach: Int,
    direction: LayoutDirection,
): Int {
    val centred = Alignment.CenterHorizontally.align(doneWidth, width, direction)
    return if (direction == LayoutDirection.Ltr) minOf(centred, width - reach - doneWidth) else maxOf(centred, reach)
}

private const val DONE = "done"
private const val ADD = "add"
