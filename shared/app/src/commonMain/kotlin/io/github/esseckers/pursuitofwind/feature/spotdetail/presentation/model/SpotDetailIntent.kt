package io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model

import kotlin.time.Instant

/** What the rider can ask of the spot detail screen. */
internal sealed interface SpotDetailIntent {
    /** Pull to refresh, the "Refresh" action screen readers get on the title, or retry after an error. */
    data object Refresh : SpotDetailIntent

    /** Show the details of the hour that starts at [start]: a tap on the chart. */
    data class SelectHour(
        val start: Instant,
    ) : SpotDetailIntent

    /** The map preview says whether the base map [loaded]: without it the preview shows a placeholder. */
    data class BaseMap(
        val loaded: Boolean,
    ) : SpotDetailIntent

    /** "Add to mine": follow a spot of the catalog that the rider does not follow yet. */
    data object Add : SpotDetailIntent
}
