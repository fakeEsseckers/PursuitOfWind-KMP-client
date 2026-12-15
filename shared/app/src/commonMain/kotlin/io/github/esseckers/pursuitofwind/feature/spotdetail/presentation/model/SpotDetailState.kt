package io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model

import io.github.esseckers.pursuitofwind.core.map.SpotMapUi
import io.github.esseckers.pursuitofwind.core.refresh.RefreshNotice
import io.github.esseckers.pursuitofwind.core.ui.DayLabel
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.feature.spotdetail.domain.entity.SpotEvaluationEntity
import org.jetbrains.compose.resources.StringResource
import kotlin.time.Duration

/**
 * The MVI state of the spot detail screen: what it shows, and the [inputs] it was computed from.
 *
 * @property header the spot's name and facts; null until the spot is known.
 * @property updatedAgo age of the forecast behind the chart; null while no chart is shown.
 * @property notice why the chart may not be current, shown above it.
 * @property baseMapFailed the map preview's base map did not load: a placeholder takes its place.
 * @property add the "Add to mine" button of a spot the rider does not follow; null when there is no such button.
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
    val add: AddUi? = null,
    val route: GeoPoint? = null,
) {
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
         * The forecast of one [day]: the [map] preview of the spot above the [chart], and the [selected] hour; [nowOffset]
         * is how far into the chart's first hour the current time is, from 0 to 1, or null when the day is not today.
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

        /** The spot is in neither the rider's spots nor the catalog. */
        SPOT,
    }
}

/**
 * The "Add to mine" button: [busy] while the spot is being added, and [error] when the last attempt failed. [drive] is the
 * drive the spot is judged with and saved with.
 */
internal data class AddUi(
    val busy: Boolean,
    val error: StringResource?,
    val drive: Duration,
)
