package id.esseckers.pursuitofwind.feature.spotdetail.presentation.mapper

import id.esseckers.pursuitofwind.core.map.MapCameraUi
import id.esseckers.pursuitofwind.core.map.MapWindUi
import id.esseckers.pursuitofwind.core.map.SpotMapUi
import id.esseckers.pursuitofwind.core.refresh.RefreshNoticeMapper
import id.esseckers.pursuitofwind.core.refresh.RefreshStatus
import id.esseckers.pursuitofwind.core.resources.Res
import id.esseckers.pursuitofwind.core.resources.spot_no_forecast
import id.esseckers.pursuitofwind.core.ui.message
import id.esseckers.pursuitofwind.data.model.Spot
import id.esseckers.pursuitofwind.engine.DecisionEngine
import id.esseckers.pursuitofwind.feature.spotdetail.domain.entity.SpotDetailSnapshotEntity
import id.esseckers.pursuitofwind.feature.spotdetail.domain.entity.SpotEvaluationEntity
import id.esseckers.pursuitofwind.feature.spotdetail.domain.mapper.SpotEvaluationMapper
import id.esseckers.pursuitofwind.feature.spotdetail.presentation.model.Selection
import id.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailInputs
import id.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailState
import id.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailState.Content
import id.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotDetailState.Missing
import id.esseckers.pursuitofwind.feature.spotdetail.presentation.model.SpotHeaderUi
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * Computes what the spot detail screen shows from its [SpotDetailInputs]. As on Today, cached data always wins over an
 * error: the error replaces the chart only when there is nothing to show, otherwise it becomes a notice above it.
 */
internal object SpotDetailStateMapper {
    fun map(inputs: SpotDetailInputs): SpotDetailState {
        val snapshot = inputs.snapshot
        val now = inputs.now
        val loading = SpotDetailState(inputs = inputs, isRefreshing = inputs.refresh.refreshing, baseMapFailed = inputs.baseMapFailed)
        if (snapshot == null || now == null) return loading
        val profile = snapshot.profile.value
        val spot = snapshot.spot.value
        val header = spot?.let { SpotHeaderUi(it.name, it.drive) }
        return when {
            spot == null -> {
                loading.copy(content = unknownContent(inputs))
            }

            profile == null -> {
                loading.copy(content = Content.Missing(Missing.PROFILE), header = header)
            }

            else -> {
                val evaluation = SpotEvaluationMapper.evaluate(profile, spot, snapshot.forecast.value, now, inputs.date)
                val forecast = SpotForecastMapper(profile, evaluation, now)
                if (forecast.isEmpty) {
                    loading.copy(content = waitingContent(snapshot, inputs.refresh), header = header, route = spot.location)
                } else {
                    val age = snapshot.forecast.updatedAt?.let { (now - it).coerceAtLeast(Duration.ZERO) }
                    val caughtUp = !snapshot.awaits(inputs.refresh)
                    loading.copy(
                        content = ready(forecast, spot, inputs),
                        header = header,
                        updatedAgo = age,
                        notice = RefreshNoticeMapper.notice(inputs.refresh, age, caughtUp),
                        evaluation = evaluation,
                        route = spot.location,
                    )
                }
            }
        }
    }

    /**
     * [state] with the hour [selection] points to. Only the selection changed, so the engine's answer and the chart stay
     * and only that hour is worked out, with its wind on the map; without a chart on screen, everything is computed as by
     * [map].
     */
    fun select(
        state: SpotDetailState,
        selection: Selection,
    ): SpotDetailState {
        val inputs = state.inputs.copy(selection = selection)
        val content = state.content as? Content.Ready
        val forecast = state.evaluation?.let { forecastOf(inputs, it) }
        if (content == null || forecast == null) return map(inputs)
        val index = forecast.indexOf(selection)
        return state.copy(
            inputs = inputs,
            content = content.copy(map = content.map.copy(wind = forecast.wind(index)), selected = forecast.details(index)),
        )
    }

    /** The chart's forecast for [inputs] from an [evaluation] already made; null without a profile or a time. */
    private fun forecastOf(
        inputs: SpotDetailInputs,
        evaluation: SpotEvaluationEntity,
    ): SpotForecastMapper? {
        val profile = inputs.snapshot?.profile?.value
        val now = inputs.now
        return if (profile != null && now != null) SpotForecastMapper(profile, evaluation, now) else null
    }

    private fun ready(
        forecast: SpotForecastMapper,
        spot: Spot,
        inputs: SpotDetailInputs,
    ): Content.Ready {
        val index = forecast.indexOf(inputs.selection)
        return Content.Ready(
            day = forecast.day,
            map = preview(spot, forecast.wind(index)),
            chart = forecast.chart(),
            selected = forecast.details(index),
            nowOffset = forecast.nowOffset,
        )
    }

    /** The map preview: the spot's pin with the arrow to its water, close enough to see the beach, and the [wind] over them. */
    private fun preview(
        spot: Spot,
        wind: MapWindUi,
    ): SpotMapUi =
        SpotMapUi(
            pin = spot.location,
            water = spot.water,
            sectors = DecisionEngine.sectorsFacing(spot.water),
            start = MapCameraUi(spot.location, MapCameraUi.SPOT_ZOOM),
            preview = true,
            wind = wind,
        )

    /**
     * What to show for a spot that is not among the rider's cached ones: that there is no such spot when it was there and
     * is deleted; otherwise nothing yet while the lookup runs, why that failed, or that there is no such spot.
     */
    private fun unknownContent(inputs: SpotDetailInputs): Content {
        val refresh = inputs.refresh
        val error = refresh.error
        return when {
            inputs.place != null -> Content.Missing(Missing.SPOT)
            refresh.refreshing || !refresh.finished -> Content.Loading
            error != null -> Content.Error(error.message())
            else -> Content.Missing(Missing.SPOT)
        }
    }

    /** What to show while there is no hour to show. */
    private fun waitingContent(
        snapshot: SpotDetailSnapshotEntity,
        refresh: RefreshStatus,
    ): Content {
        val error = refresh.error
        val startedAt = refresh.startedAt
        return when {
            refresh.refreshing || !refresh.finished -> Content.Loading

            error != null -> Content.Error(error.message())

            // The refresh worked, but the cache has not caught up with it yet.
            startedAt != null && !snapshot.reflects(startedAt) -> Content.Loading

            else -> Content.Error(Res.string.spot_no_forecast)
        }
    }

    /**
     * True in the moment after a refresh and before the cache shows the forecast it fetched: what is shown is about to
     * be replaced.
     */
    private fun SpotDetailSnapshotEntity.awaits(refresh: RefreshStatus): Boolean {
        val startedAt = refresh.startedAt ?: return false
        return !reflects(startedAt)
    }

    /** True when the cached forecast was written by a refresh started at [startedAt] or later. */
    private fun SpotDetailSnapshotEntity.reflects(startedAt: Instant): Boolean = forecast.updatedAt?.let { it >= startedAt } == true
}
