package io.github.esseckers.pursuitofwind.core.designsystem.component

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Sizes
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Spacing

/**
 * A quiet pill with a spot's name, nothing else: no border, no icon. Its fill is the surrounding content color at a low
 * alpha, so it sits on any card in either theme and its text keeps the card's own contrast. A button for screen readers,
 * which say [onClickLabel]; at least [Sizes.touchTarget] to press each way, whatever the pill drawn, and the press shows
 * on the pill, not on the larger area that takes it. A name too long for the width wraps inside the chip, which is then
 * a rounded rectangle instead of a pill: the corners have a fixed radius, so they never reach the text.
 */
@Composable
internal fun SpotChip(
    name: String,
    onClickLabel: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactions = remember { MutableInteractionSource() }
    Box(
        modifier =
            modifier
                .sizeIn(minWidth = Sizes.touchTarget, minHeight = Sizes.touchTarget)
                .clickable(
                    interactionSource = interactions,
                    indication = null,
                    onClickLabel = onClickLabel,
                    role = Role.Button,
                    onClick = onClick,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = SpotChipShape,
            color = LocalContentColor.current.copy(alpha = SPOT_CHIP_FILL_ALPHA),
            contentColor = LocalContentColor.current,
            modifier = Modifier.clip(SpotChipShape).indication(interactions, LocalIndication.current),
        ) {
            Text(
                text = name,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.padding(horizontal = Spacing.m, vertical = Spacing.s),
            )
        }
    }
}

/** A pill while the chip is no taller than a touch target; the radius does not grow with a name that wraps. */
private val SpotChipShape = RoundedCornerShape(Sizes.touchTarget / 2)

/** The content color at this alpha over a card: a quiet grey-like tint that keeps the name above 7:1 in both themes. */
private const val SPOT_CHIP_FILL_ALPHA = 0.12f
