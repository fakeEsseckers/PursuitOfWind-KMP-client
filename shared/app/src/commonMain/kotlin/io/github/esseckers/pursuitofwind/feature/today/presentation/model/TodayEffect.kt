package io.github.esseckers.pursuitofwind.feature.today.presentation.model

import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import kotlinx.datetime.LocalDate

/** One-off events of the Today screen, handled by the app outside the screen. */
internal sealed interface TodayEffect {
    /** Navigate to the forecast of [spotId] at [date]. */
    data class OpenSpot(
        val spotId: SpotId,
        val date: LocalDate,
    ) : TodayEffect

    /** Open a maps app with the way to [destination]. */
    data class OpenRoute(
        val destination: GeoPoint,
    ) : TodayEffect

    /** Open the site of the forecast's source. */
    data object OpenForecastSource : TodayEffect

    /** Navigate to the profile. */
    data object OpenProfile : TodayEffect

    /** Navigate to the spot picker. */
    data object PickSpots : TodayEffect

    /** Navigate to the form that offers [offer] to the crew. */
    data class OfferRide(
        val offer: RideOfferUi,
    ) : TodayEffect
}
