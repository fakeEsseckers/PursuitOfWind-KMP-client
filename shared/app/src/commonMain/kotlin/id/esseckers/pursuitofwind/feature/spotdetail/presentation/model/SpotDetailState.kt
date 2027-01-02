package id.esseckers.pursuitofwind.feature.spotdetail.presentation.model

import id.esseckers.pursuitofwind.core.map.SpotMapUi
import id.esseckers.pursuitofwind.core.refresh.RefreshNotice
import id.esseckers.pursuitofwind.core.ui.DayLabel
import id.esseckers.pursuitofwind.data.model.GeoPoint
import id.esseckers.pursuitofwind.feature.spotdetail.domain.entity.SpotEvaluationEntity
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.StringResource
import kotlin.time.Duration

/**
 * The MVI state of the spot detail screen: what it shows, and the [inputs] it was computed from.
 *
 * @property header the spot's name and facts; null until the spot is known.
 * @property updatedAgo age of the forecast behind the chart; null while no chart is shown.
 * @property notice why the chart may not be current, shown above it.
 * @property baseMapFailed the map preview's base map did not load: a placeholder takes its place.
 * @property route the spot's place, where the "Route" button leads; null while the spot or the rider's profile is missing.
 * @property inputs what the reducer computes the rest from. The view does not read it.
 * @property evaluation the engine's answer for the chart on screen, kept so that choosing an hour only works out that
 *   hour; null while no chart is shown. The view does not read it.
 */
internal data class SpotDetailState(
    val inputs: SpotDetailInputs,
    val content: Content = Content.Loading,
    val header: SpotHeaderUi? = null,
    val isRefreshing: Boolean = false,
    val updatedAgo: Duration? = null,
    val notice: RefreshNotice? = null,
    val baseMapFailed: Boolean = false,
    val evaluation: SpotEvaluationEntity? = null,
    val route: GeoPoint? = null,
) {
    /** The day the rider is looking at, local to the spot; null while no chart is shown. */
    val date: LocalDate? get() = evaluation?.date

    sealed interface Content {
        data object Loading : Content

        /** Nothing to show until the rider adds what is [missing]. */
        data class Missing(
            val missing: SpotDetailState.Missing,
        ) : Content

        /** Nothing cached to show: the last refresh failed, or brought no forecast. */
        data class Error(
            val message: StringResource,
        ) : Content

        /**
         * The forecast of one [day]: the [map] preview of the spot above the [chart], with the wind of the [selected] hour
         * over it, and that hour in words; [nowOffset] is how far into the chart's first hour the current time is, from 0 to
         * 1, or null when the day is not today.
         * Each part keeps its instance while it does not change, so Compose redraws only what did.
         */
        data class Ready(
            val day: DayLabel,
            val map: SpotMapUi,
            val chart: WindChartUi,
            val selected: HourDetailsUi,
            val nowOffset: Float?,
        ) : Content
    }

    enum class Missing {
        /** The rider's profile is not in the cache. */
        PROFILE,

        /** The spot is not one of the rider's. */
        SPOT,
    }
}
