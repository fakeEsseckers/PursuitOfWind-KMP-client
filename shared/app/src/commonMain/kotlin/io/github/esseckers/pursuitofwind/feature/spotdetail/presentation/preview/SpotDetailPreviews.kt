package io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import io.github.esseckers.pursuitofwind.core.designsystem.theme.PursuitOfWindTheme
import io.github.esseckers.pursuitofwind.core.map.MapLibreSpotMap
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailState
import io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.view.SpotDetailScreen

// One preview per state of the spot detail screen, on the data in SpotDetailPreviewData.

@Composable
private fun SpotDetailPreview(
    state: SpotDetailState,
    darkTheme: Boolean = false,
) {
    PursuitOfWindTheme(darkTheme = darkTheme) {
        SpotDetailScreen(
            state = state,
            map = MapLibreSpotMap(),
            onIntent = {},
            onBack = {},
            onOpenMap = {},
            onRoute = {},
            onOpenForecastSource = {},
        )
    }
}

@Preview
@Composable
private fun SpotDetailReadyPreview() = SpotDetailPreview(SpotDetailPreviewData.ready)

@Preview
@Composable
private fun SpotDetailReadyDarkPreview() = SpotDetailPreview(SpotDetailPreviewData.ready, darkTheme = true)

@Preview
@Composable
private fun SpotDetailTomorrowPreview() = SpotDetailPreview(SpotDetailPreviewData.tomorrow)

@Preview
@Composable
private fun SpotDetailOfflinePreview() = SpotDetailPreview(SpotDetailPreviewData.offline)

@Preview
@Composable
private fun SpotDetailMapOfflinePreview() = SpotDetailPreview(SpotDetailPreviewData.mapOffline)

@Preview
@Composable
private fun SpotDetailCatalogSpotPreview() = SpotDetailPreview(SpotDetailPreviewData.catalogSpot)

@Preview
@Composable
private fun SpotDetailCatalogSpotDarkPreview() = SpotDetailPreview(SpotDetailPreviewData.catalogSpot, darkTheme = true)

@Preview
@Composable
private fun SpotDetailAddingPreview() = SpotDetailPreview(SpotDetailPreviewData.adding)

@Preview
@Composable
private fun SpotDetailAddFailedPreview() = SpotDetailPreview(SpotDetailPreviewData.addFailed)

@Preview
@Composable
private fun SpotDetailNotFoundPreview() = SpotDetailPreview(SpotDetailPreviewData.notFound)

@Preview
@Composable
private fun SpotDetailLoadingPreview() = SpotDetailPreview(SpotDetailPreviewData.loading)

@Preview
@Composable
private fun SpotDetailErrorDarkPreview() = SpotDetailPreview(SpotDetailPreviewData.error, darkTheme = true)
