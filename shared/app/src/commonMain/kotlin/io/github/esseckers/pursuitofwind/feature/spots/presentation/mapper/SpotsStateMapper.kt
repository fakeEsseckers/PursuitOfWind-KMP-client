package io.github.esseckers.pursuitofwind.feature.spots.presentation.mapper

import io.github.esseckers.pursuitofwind.core.refresh.RefreshNoticeMapper
import io.github.esseckers.pursuitofwind.core.ui.message
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.MySpotUi
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsInputs
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState
import io.github.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState.Content

/** Pure rules of the Spots tab: what it shows for its inputs, the cached spots, without the ones being removed. */
internal object SpotsStateMapper {
    fun map(inputs: SpotsInputs): SpotsState {
        val refresh = inputs.refresh
        val base = SpotsState(isRefreshing = refresh.refreshing, inputs = inputs)
        val cached = inputs.cached ?: return base
        val listed = cached.value.filter { it.id !in inputs.removing }.map { spotUi(it, restoring = false) }
        // A spot coming back after "Undo" shows at once, in its place by name, until the cache holds the one added for it,
        // which has another id.
        val returning =
            inputs.restoring.values
                .filter { spot -> cached.value.none { it.isAgain(spot) } }
                .map { spotUi(it, restoring = true) }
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
        restoring: Boolean,
    ): MySpotUi = MySpotUi(id = spot.id, name = spot.name, drive = spot.drive, restoring = restoring)
}
