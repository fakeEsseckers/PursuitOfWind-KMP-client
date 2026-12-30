package id.esseckers.pursuitofwind.data.internal.mapping

import id.esseckers.pursuitofwind.contract.ForecastHourDto
import id.esseckers.pursuitofwind.contract.ModelWindDto
import id.esseckers.pursuitofwind.contract.SectorDto
import id.esseckers.pursuitofwind.engine.model.Bearing
import id.esseckers.pursuitofwind.engine.model.ForecastHour
import id.esseckers.pursuitofwind.engine.model.ModelId
import id.esseckers.pursuitofwind.engine.model.ModelWind
import id.esseckers.pursuitofwind.engine.model.Sector
import id.esseckers.pursuitofwind.engine.model.WindSpeed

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
