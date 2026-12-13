package io.github.esseckers.pursuitofwind.feature.spots.presentation.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import io.github.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme
import io.github.esseckers.pursuitofwind.core.map.MapLibreSpotMap
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState
import io.github.esseckers.pursuitofwind.feature.spots.presentation.view.NoSpotChosen
import io.github.esseckers.pursuitofwind.feature.spots.presentation.view.SpotsScreen

// One preview per state of the Spots tab, on the data in SpotsPreviewData.

@Composable
private fun SpotsPreview(
    state: SpotsState,
    darkTheme: Boolean = false,
) {
    PursuitOfWindTheme(darkTheme = darkTheme) { SpotsScreen(state = state, map = MapLibreSpotMap(), onIntent = {}) }
}

@Preview
@Composable
private fun SpotsReadyPreview() = SpotsPreview(SpotsPreviewData.ready)

@Preview
@Composable
private fun SpotsReadyDarkPreview() = SpotsPreview(SpotsPreviewData.ready, darkTheme = true)

@Preview
@Composable
private fun SpotsOnMapPreview() = SpotsPreview(SpotsPreviewData.onMap)

@Preview
@Composable
private fun SpotsOnMapDarkPreview() = SpotsPreview(SpotsPreviewData.onMap, darkTheme = true)

@Preview
@Composable
private fun SpotsMapOfflinePreview() = SpotsPreview(SpotsPreviewData.mapChosenOffline)

@Preview
@Composable
private fun SpotsSavingPreview() = SpotsPreview(SpotsPreviewData.saving)

@Preview
@Composable
private fun SpotsRestoringPreview() = SpotsPreview(SpotsPreviewData.restoring)

@Preview
@Composable
private fun SpotsOfflinePreview() = SpotsPreview(SpotsPreviewData.offline)

@Preview
@Composable
private fun SpotsLoadingPreview() = SpotsPreview(SpotsPreviewData.loading)

@Preview
@Composable
private fun SpotsEmptyPreview() = SpotsPreview(SpotsPreviewData.empty)

@Preview
@Composable
private fun SpotsEmptyOnMapPreview() = SpotsPreview(SpotsPreviewData.emptyOnMap)

@Preview
@Composable
private fun SpotsEmptyOnMapDarkPreview() = SpotsPreview(SpotsPreviewData.emptyOnMap, darkTheme = true)

@Preview
@Composable
private fun SpotsErrorDarkPreview() = SpotsPreview(SpotsPreviewData.error, darkTheme = true)

@Preview
@Composable
private fun NoSpotChosenPreview() = PursuitOfWindTheme(darkTheme = false) { NoSpotChosen() }

@Preview
@Composable
private fun NoSpotChosenDarkPreview() = PursuitOfWindTheme(darkTheme = true) { NoSpotChosen() }

@Preview
@Composable
private fun SpotsLocatingPreview() = SpotsPreview(SpotsPreviewData.locating)

@Preview
@Composable
private fun SpotsLocationOffPreview() = SpotsPreview(SpotsPreviewData.locationOff)

@Preview
@Composable
private fun SpotsLocationOffDarkPreview() = SpotsPreview(SpotsPreviewData.locationOff, darkTheme = true)

@Preview
@Composable
private fun SpotsNoPositionPreview() = SpotsPreview(SpotsPreviewData.noPosition)
