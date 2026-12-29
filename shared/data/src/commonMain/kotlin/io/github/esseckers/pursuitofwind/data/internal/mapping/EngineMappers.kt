package io.github.esseckers.pursuitofwind.data.internal.mapping

import io.github.esseckers.pursuitofwind.contract.ForecastHourDto
import io.github.esseckers.pursuitofwind.contract.ModelWindDto
import io.github.esseckers.pursuitofwind.contract.SectorDto
import io.github.esseckers.pursuitofwind.engine.model.Bearing
import io.github.esseckers.pursuitofwind.engine.model.ForecastHour
import io.github.esseckers.pursuitofwind.engine.model.ModelId
import io.github.esseckers.pursuitofwind.engine.model.ModelWind
import io.github.esseckers.pursuitofwind.engine.model.Sector
import io.github.esseckers.pursuitofwind.engine.model.WindSpeed

// API → domain and engine types, in one place: the cache's rows go through these after they are decoded.

internal fun SectorDto.toSector(): Sector = Sector.of(fromDeg, toDeg)

internal fun ModelWindDto.toModelWind(): ModelWind = ModelWind(WindSpeed(meanMps), WindSpeed(gustMps), Bearing(bearingDeg))

internal fun ForecastHourDto.toForecastHour(): ForecastHour =
    ForecastHour(
        start = start,
        byModel = models.associate { ModelId(it.model) to it.toModelWind() },
        precipMm = precipitationMm,
        tempC = temperatureC,
        thunderRisk = thunderRisk.toModel(),
        isDaylight = isDaylight,
    )
