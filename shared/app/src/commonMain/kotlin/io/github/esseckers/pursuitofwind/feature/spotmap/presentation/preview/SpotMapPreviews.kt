package io.github.esseckers.pursuitofwind.feature.spotmap.presentation.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import io.github.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme
import io.github.esseckers.pursuitofwind.core.map.MapLibreSpotMap
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.model.SpotMapState
import io.github.esseckers.pursuitofwind.feature.spotmap.presentation.view.SpotMapScreen

// One preview per panel of the map of spots, on the data in SpotMapPreviewData. MapLibre draws a gray box in a
// preview: the panels are what these show.

@Composable
private fun SpotMapPreview(
    state: SpotMapState,
    darkTheme: Boolean = false,
) {
    PursuitOfWindTheme(darkTheme = darkTheme) { SpotMapScreen(state = state, map = MapLibreSpotMap(), onIntent = {}, onBack = {}) }
}

@Preview
@Composable
private fun SpotMapLoadingPreview() = SpotMapPreview(SpotMapPreviewData.loading)

@Preview
@Composable
private fun SpotMapPlacingPreview() = SpotMapPreview(SpotMapPreviewData.placing)

@Preview
@Composable
private fun SpotMapPlacingDarkPreview() = SpotMapPreview(SpotMapPreviewData.placing, darkTheme = true)

@Preview
@Composable
private fun SpotMapOfflineDarkPreview() = SpotMapPreview(SpotMapPreviewData.offline, darkTheme = true)

@Preview
@Composable
private fun SpotMapTypingPreview() = SpotMapPreview(SpotMapPreviewData.typing)

@Preview
@Composable
private fun SpotMapFoundPreview() = SpotMapPreview(SpotMapPreviewData.found)

@Preview
@Composable
private fun SpotMapFoundDarkPreview() = SpotMapPreview(SpotMapPreviewData.found, darkTheme = true)

@Preview
@Composable
private fun SpotMapLinkWithoutPlacePreview() = SpotMapPreview(SpotMapPreviewData.linkWithoutPlace)

@Preview
@Composable
private fun SpotMapNearbyPreview() = SpotMapPreview(SpotMapPreviewData.nearby)

@Preview
@Composable
private fun SpotMapShoringPreview() = SpotMapPreview(SpotMapPreviewData.shoring)

@Preview
@Composable
private fun SpotMapShoredPreview() = SpotMapPreview(SpotMapPreviewData.shored)

@Preview
@Composable
private fun SpotMapShoredDarkPreview() = SpotMapPreview(SpotMapPreviewData.shored, darkTheme = true)

@Preview
@Composable
private fun SpotMapNamingPreview() = SpotMapPreview(SpotMapPreviewData.naming)

@Preview
@Composable
private fun SpotMapNamedPreview() = SpotMapPreview(SpotMapPreviewData.named)

@Preview
@Composable
private fun SpotMapSaveFailedPreview() = SpotMapPreview(SpotMapPreviewData.saveFailed)

@Preview
@Composable
private fun SpotMapEditingPreview() = SpotMapPreview(SpotMapPreviewData.editing)

@Preview
@Composable
private fun SpotMapMovingPreview() = SpotMapPreview(SpotMapPreviewData.moving)

@Preview
@Composable
private fun SpotMapShowingPreview() = SpotMapPreview(SpotMapPreviewData.showing)

@Preview
@Composable
private fun SpotMapLocatingPreview() = SpotMapPreview(SpotMapPreviewData.locating)

@Preview
@Composable
private fun SpotMapLocationOffPreview() = SpotMapPreview(SpotMapPreviewData.locationOff)

@Preview
@Composable
private fun SpotMapLocationOffDarkPreview() = SpotMapPreview(SpotMapPreviewData.locationOff, darkTheme = true)

@Preview
@Composable
private fun SpotMapNoPositionPreview() = SpotMapPreview(SpotMapPreviewData.noPosition)
