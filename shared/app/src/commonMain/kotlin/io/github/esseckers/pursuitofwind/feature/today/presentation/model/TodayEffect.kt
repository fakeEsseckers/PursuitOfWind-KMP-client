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

    /** Offer the message about the session of [day] to the apps that take text. */
    data class Share(
        val day: DayUi.Go,
    ) : TodayEffect

    /** Open the site of the forecast's source. */
    data object OpenForecastSource : TodayEffect

    /** Navigate to the profile. */
    data object OpenProfile : TodayEffect

    /** Navigate to the map to add a spot. */
    data object AddSpot : TodayEffect

    /** Navigate to the list of spots. */
    data object OpenSpots : TodayEffect
}
