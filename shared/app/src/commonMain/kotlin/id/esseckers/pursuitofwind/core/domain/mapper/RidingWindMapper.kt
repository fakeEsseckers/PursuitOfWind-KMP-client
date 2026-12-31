package id.esseckers.pursuitofwind.core.domain.mapper

import id.esseckers.pursuitofwind.engine.DecisionEngine
import id.esseckers.pursuitofwind.engine.model.ForecastHour
import id.esseckers.pursuitofwind.engine.model.RiderProfile
import id.esseckers.pursuitofwind.engine.model.SessionWindow
import id.esseckers.pursuitofwind.engine.model.SpotConfig
import id.esseckers.pursuitofwind.engine.model.WindSpeed

/** The wind the app shows for a session window. */
internal object RidingWindMapper {
    /**
     * The consensus mean wind of each of the spot's [hours] the rider can actually ride in [window]: from the arrival to
     * its end.
     */
    fun meanWinds(
        window: SessionWindow,
        config: SpotConfig,
        hours: List<ForecastHour>,
        rider: RiderProfile,
    ): List<WindSpeed> =
        hours
            .filter { window.hasRidingIn(it.start) }
            .map { DecisionEngine.evaluateHour(it, rider, config).wind.mean }
}
