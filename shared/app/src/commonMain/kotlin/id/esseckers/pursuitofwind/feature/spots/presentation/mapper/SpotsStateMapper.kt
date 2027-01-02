package id.esseckers.pursuitofwind.feature.spots.presentation.mapper

import id.esseckers.pursuitofwind.core.refresh.RefreshNoticeMapper
import id.esseckers.pursuitofwind.core.ui.SPOT_DRIVE_STEPS
import id.esseckers.pursuitofwind.core.ui.message
import id.esseckers.pursuitofwind.data.model.Spot
import id.esseckers.pursuitofwind.feature.spots.presentation.model.MySpotUi
import id.esseckers.pursuitofwind.feature.spots.presentation.model.RemovalUi
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsInputs
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsState.Content
import id.esseckers.pursuitofwind.feature.spots.presentation.model.SpotsTab
import kotlin.time.Duration.Companion.minutes

/** Pure rules of the Spots tab: what it shows for its inputs, with the rider's unsaved changes on top of the cache. */
internal object SpotsStateMapper {
    fun map(inputs: SpotsInputs): SpotsState {
        val refresh = inputs.refresh
        val base = SpotsState(tab = inputs.tab, isRefreshing = refresh.refreshing && inputs.pulled, inputs = inputs)
        val cached = inputs.cached ?: return base
        val spots = spots(cached.value, inputs)
        val shown = if (inputs.tab == SpotsTab.ALL) spots else spots.filter { it.inForecast }
        val error = refresh.shownError
        val content =
            when {
                shown.isNotEmpty() -> Content.Ready(shown)

                spots.isNotEmpty() -> Content.NoneInForecast

                error != null && cached.updatedAt == null -> Content.Error(error.message())

                // Whether there are none is known only once the spots were fetched, so a retry of the first fetch loads again.
                cached.updatedAt != null || (refresh.finished && !refresh.refreshing) -> Content.Empty

                else -> Content.Loading
            }
        return base.copy(
            content = content,
            // Cached spots win over an error: they stay, with a notice above them.
            notice = if (spots.isNotEmpty()) RefreshNoticeMapper.notice(error) else null,
            removal = spots.firstOrNull { it.id == inputs.confirming }?.let { RemovalUi(it.id, it.name) },
        )
    }

    /** Every spot by name, without the ones being removed and with the ones coming back. */
    private fun spots(
        cached: List<Spot>,
        inputs: SpotsInputs,
    ): List<MySpotUi> {
        val listed =
            cached
                .filter { it.id !in inputs.removing }
                .map { spotUi(it, inForecast = it.id !in inputs.leftOut, edit = inputs.edits[it.id]).copy(wind = inputs.winds[it.id]) }
        // A spot coming back after "Undo" shows at once, in its place by name, until the cache holds the one added for it,
        // which has another id.
        val returning =
            inputs.restoring.values
                .filter { removed -> cached.none { it.isAgain(removed.spot) } }
                .map { spotUi(it.spot, it.inForecast, edit = null).copy(canShorten = false, canLengthen = false, restoring = true) }
        return if (returning.isEmpty()) listed else (listed + returning).sortedBy { it.name }
    }

    private fun Spot.isAgain(removed: Spot): Boolean = name == removed.name && location == removed.location

    private fun spotUi(
        spot: Spot,
        inForecast: Boolean,
        edit: Int?,
    ): MySpotUi {
        val drive = SPOT_DRIVE_STEPS.stepper(edit ?: spot.drive.inWholeMinutes.toInt())
        return MySpotUi(
            id = spot.id,
            name = spot.name,
            location = spot.location,
            inForecast = inForecast,
            drive = drive.value.minutes,
            canShorten = drive.canDecrease,
            canLengthen = drive.canIncrease,
            saving = edit != null,
            restoring = false,
        )
    }
}
