package io.github.esseckers.pursuitofwind.feature.spots.presentation.mapper

import io.github.esseckers.pursuitofwind.core.refresh.RefreshNoticeMapper
import io.github.esseckers.pursuitofwind.core.ui.SPOT_DRIVE_STEPS
import io.github.esseckers.pursuitofwind.core.ui.message
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.MySpotUi
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsInputs
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState.Content
import kotlin.time.Duration.Companion.minutes

/** Pure rules of the Spots tab: what it shows for its inputs, with the rider's unsaved changes on top of the cache. */
internal object SpotsStateMapper {
    fun map(inputs: SpotsInputs): SpotsState {
        val refresh = inputs.refresh
        val base = SpotsState(isRefreshing = refresh.refreshing, inputs = inputs)
        val cached = inputs.cached ?: return base
        val listed = cached.value.filter { it.id !in inputs.removing }.map { spotUi(it, inputs.edits[it.id]) }
        // A spot coming back after "Undo" shows at once, in its place by name, until the cache holds the one added for it,
        // which has another id.
        val returning =
            inputs.restoring.values
                .filter { spot -> cached.value.none { it.isAgain(spot) } }
                .map(::returningUi)
        val spots = if (returning.isEmpty()) listed else (listed + returning).sortedBy { it.name }
        val error = refresh.shownError
        val content =
            when {
                spots.isNotEmpty() -> Content.Ready(spots)
                error != null && cached.updatedAt == null -> Content.Error(error.message())
                refresh.finished || cached.updatedAt != null -> Content.Empty
                else -> Content.Loading
            }
        // Cached spots win over an error: the list stays, with a notice above it.
        return base.copy(content = content, notice = if (content is Content.Ready) RefreshNoticeMapper.notice(error) else null)
    }

    private fun Spot.isAgain(removed: Spot): Boolean = name == removed.name && location == removed.location

    private fun spotUi(
        spot: Spot,
        edit: Int?,
    ): MySpotUi {
        val drive = SPOT_DRIVE_STEPS.stepper(edit ?: spot.drive.inWholeMinutes.toInt())
        return MySpotUi(
            id = spot.id,
            name = spot.name,
            drive = drive.value.minutes,
            canShorten = drive.canDecrease,
            canLengthen = drive.canIncrease,
            saving = edit != null,
            restoring = false,
        )
    }

    /** A removed spot as it was, while it is added again; it cannot change until it is. */
    private fun returningUi(spot: Spot): MySpotUi =
        MySpotUi(
            id = spot.id,
            name = spot.name,
            drive = spot.drive,
            canShorten = false,
            canLengthen = false,
            saving = false,
            restoring = true,
        )
}
