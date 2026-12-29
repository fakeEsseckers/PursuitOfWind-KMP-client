package io.github.esseckers.pursuitofwind.feature.today.presentation.model

import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import kotlinx.datetime.LocalDate

/** What the rider can ask of the Today screen. */
internal sealed interface TodayIntent {
    /** Pull to refresh, or retry after an error. */
    data object Refresh : TodayIntent

    /** Show the hourly forecast of [spotId], at [date] (local to the spot). */
    data class OpenSpot(
        val spotId: SpotId,
        val date: LocalDate,
    ) : TodayIntent

    /** "Route": show the way to the spot at [destination] in a maps app. */
    data class OpenRoute(
        val destination: GeoPoint,
    ) : TodayIntent

    /** "Share": send the session of [day] to a friend. */
    data class Share(
        val day: DayUi.Go,
    ) : TodayIntent

    /** The credit under the answers: show the site of the forecast's source. */
    data object OpenForecastSource : TodayIntent

    /** Set up the profile that is still missing. */
    data object SetUpProfile : TodayIntent

    /** Add the first spot. */
    data object AddSpot : TodayIntent

    /** Choose which spots get an answer, when none does. */
    data object ChooseSpots : TodayIntent
}
