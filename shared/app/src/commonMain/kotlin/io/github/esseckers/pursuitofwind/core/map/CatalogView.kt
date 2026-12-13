package io.github.esseckers.pursuitofwind.core.map

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import io.github.esseckers.pursuitofwind.core.designsystem.theme.Sizes
import io.github.esseckers.pursuitofwind.core.resources.Res
import io.github.esseckers.pursuitofwind.core.resources.spots_view_list
import io.github.esseckers.pursuitofwind.core.resources.spots_view_map
import org.jetbrains.compose.resources.stringResource

/** How a catalog of spots shows: on the map, where it is clear where each spot is, or as a list of names. The map comes first. */
internal enum class CatalogView {
    MAP,
    LIST,
}

/**
 * "Map | List": the switch between the two ways a catalog of spots shows, for the spot picker and the Spots tab. Tags:
 * `<tagPrefix>.view`, and `<tagPrefix>.view.MAP` and `.LIST` for the two choices.
 */
@Composable
internal fun CatalogViewSwitch(
    view: CatalogView,
    onChoose: (CatalogView) -> Unit,
    tagPrefix: String,
    modifier: Modifier = Modifier,
) {
    val labels = mapOf(CatalogView.MAP to Res.string.spots_view_map, CatalogView.LIST to Res.string.spots_view_list)
    SingleChoiceSegmentedButtonRow(modifier = modifier.widthIn(max = Sizes.contentMaxWidth).fillMaxWidth().testTag("$tagPrefix.view")) {
        CatalogView.entries.forEachIndexed { index, choice ->
            SegmentedButton(
                selected = choice == view,
                onClick = { onChoose(choice) },
                shape = SegmentedButtonDefaults.itemShape(index = index, count = CatalogView.entries.size),
                modifier = Modifier.testTag("$tagPrefix.view.${choice.name}"),
            ) {
                Text(stringResource(labels.getValue(choice)))
            }
        }
    }
}
