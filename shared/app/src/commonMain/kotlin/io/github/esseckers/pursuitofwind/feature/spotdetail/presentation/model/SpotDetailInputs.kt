package io.github.esseckers.pursuitofwind.feature.spotdetail.presentation.model

import io.github.esseckers.pursuitofwind.core.refresh.RefreshStatus
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.spotdetail.domain.entity.SpotDetailSnapshotEntity
import kotlinx.datetime.LocalDate
import kotlin.time.Instant

/**
 * What [SpotDetailState] is computed from: the spot, the [date] the screen was opened for, its cached [snapshot], the time
 * [now], the refresh, and which hour the rider looks at. [snapshot] and [now] are null until they first arrive.
 *
 * @property date the day to show, local to the spot; null for today. A day in the past, or one the forecast does not
 *   cover, shows today.
 * @property place where the spot lay when its forecast was last asked for, or when it was first seen; null for a spot that
 *   was never among the rider's here. A spot with a place that is not in [snapshot] any more was deleted.
 * @property baseMapFailed the map preview could not load its base map (no connection).
 */
internal data class SpotDetailInputs(
    val spotId: SpotId,
    val date: LocalDate? = null,
    val selection: Selection = Selection.First,
    val snapshot: SpotDetailSnapshotEntity? = null,
    val now: Instant? = null,
    val refresh: RefreshStatus = RefreshStatus(),
    val place: GeoPoint? = null,
    val baseMapFailed: Boolean = false,
)

/** Which hour the details line shows. The state mapper resolves it against the hours on the chart. */
internal sealed interface Selection {
    /** The start of the first window worth riding on the day shown, or its first hour. */
    data object First : Selection

    /** The hour that starts at [start]; the default hour when it is not on the chart. */
    data class Hour(
        val start: Instant,
    ) : Selection
}
