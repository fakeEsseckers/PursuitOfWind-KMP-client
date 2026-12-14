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
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Spacing

/**
 * The buttons that float over the list or the map: [done] at the bottom centre and [addSpot], as tall as it, at the
 * bottom right, clear of the navigation bar and the cutouts. Side by side the two share their bottom, so they sit on
 * one line. When both do not fit side by side (a narrow phone, a large font, the failed save's message over "Done"),
 * [addSpot] sits above [done], at the end, so they never overlap. The whole is as tall as what it takes, which the
 * screen measures to keep the list and the map's panel clear of it.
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
        // "Done" is centred, so the room for the add button beside it is what is left to the right of that.
        val beside = doneItem == null || addItem == null || width - addItem.width >= (width + doneItem.width) / 2 + gapPx
        val height =
            when {
                doneItem == null -> addItem?.height ?: 0
                addItem == null -> doneItem.height
                beside -> maxOf(doneItem.height, addItem.height)
                else -> doneItem.height + gapPx + addItem.height
            }
        // `align` already takes the layout direction into account, so the items are placed at absolute positions.
        layout(width, height) {
            doneItem?.let {
                it.place(Alignment.CenterHorizontally.align(it.width, width, layoutDirection), height - it.height)
            }
            addItem?.let {
                val top = if (beside) height - it.height else 0
                it.place(Alignment.End.align(it.width, width, layoutDirection), top)
            }
        }
    }
}

private const val DONE = "done"
private const val ADD = "add"
