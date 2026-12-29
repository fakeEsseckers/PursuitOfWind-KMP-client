package io.github.esseckers.pursuitofwind.data.internal.mapping

import io.github.esseckers.pursuitofwind.contract.ForecastHourDto
import io.github.esseckers.pursuitofwind.contract.GeoPointDto
import io.github.esseckers.pursuitofwind.contract.ModelWindDto
import io.github.esseckers.pursuitofwind.contract.SectorDto
import io.github.esseckers.pursuitofwind.contract.SpotDto
import io.github.esseckers.pursuitofwind.contract.ThunderRiskDto
import io.github.esseckers.pursuitofwind.data.fake.THURSDAY_MORNING
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.data.model.Spot
import io.github.esseckers.pursuitofwind.engine.model.Bearing
import io.github.esseckers.pursuitofwind.engine.model.Sector
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes

/** The engine sees the same spot and hour whether it reads them from the API or from the cache. */
class EngineMappersTest {
    private val hour =
        ForecastHourDto(
            start = THURSDAY_MORNING,
            models =
                listOf(
                    ModelWindDto("icon-d2", meanMps = 8.2, gustMps = 10.5, bearingDeg = 245.0),
                    ModelWindDto("ecmwf", meanMps = 7.4, gustMps = 9.8, bearingDeg = 250.0),
                ),
            precipitationMm = 0.2,
            temperatureC = 17.5,
            thunderRisk = ThunderRiskDto.MEDIUM,
            isDaylight = true,
        )

    private val dunePoint =
        SpotDto(
            id = "spt_0001",
            name = "Dune Point",
            location = GeoPointDto(55.0157, 8.4352),
            timeZone = "Europe/Berlin",
            rideableSectors = listOf(SectorDto(230.0, 20.0)),
            dangerSectors = listOf(SectorDto(90.0, 180.0)),
            waterBearingDeg = 300.0,
            driveMinutes = 95,
        )

    @Test
    fun `an hour reads the same straight from the API and through the cache`() {
        assertEquals(hour.toForecastHour(), hour.toEntity("spt_0001").toForecastHour())
    }

    @Test
    fun `a spot reads through the cache as the API gave it and brings its drive to the engine`() {
        val spot = dunePoint.toEntity().toSpot()

        assertEquals(
            Spot(
                id = SpotId("spt_0001"),
                name = "Dune Point",
                location = GeoPoint(55.0157, 8.4352),
                timeZone = TimeZone.of("Europe/Berlin"),
                rideableSectors = listOf(Sector.of(230.0, 20.0)),
                dangerSectors = listOf(Sector.of(90.0, 180.0)),
                water = Bearing(300.0),
                drive = 95.minutes,
            ),
            spot,
        )
        assertEquals(95.minutes, spot.toSpotConfig().drive)
    }

    @Test
    fun `a spot in a time zone this phone does not know reads in the phone's own and is cached under the server's name for it`() {
        val cached = validEntities(listOf(dunePoint.copy(timeZone = "Mars/Olympus"))).single()

        assertEquals("Mars/Olympus", cached.timeZone)
        val tokyo = TimeZone.of("Asia/Tokyo")
        assertEquals(dunePoint.toEntity().toSpot().copy(timeZone = tokyo), cached.toSpot(phonesZone = tokyo))
        assertEquals(TimeZone.of("Europe/Berlin"), dunePoint.toEntity().toSpot(phonesZone = tokyo).timeZone)
    }

    @Test
    fun `a spot whose sectors cannot be read is left out and the others stay`() {
        val broken = dunePoint.copy(id = "spt_0002", rideableSectors = listOf(SectorDto(20.0, 20.0)))

        assertEquals(listOf("spt_0001"), validEntities(listOf(broken, dunePoint)).map { it.id })
    }

    @Test
    fun `a sector across north keeps its ends`() {
        assertEquals(Sector.of(300.0, 60.0), SectorDto(300.0, 60.0).toSector())
    }
}
