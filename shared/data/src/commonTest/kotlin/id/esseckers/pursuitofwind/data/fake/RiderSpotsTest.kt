package id.esseckers.pursuitofwind.data.fake

import id.esseckers.pursuitofwind.contract.ApiRoute
import id.esseckers.pursuitofwind.contract.GeoPointDto
import id.esseckers.pursuitofwind.contract.ProblemCode
import id.esseckers.pursuitofwind.contract.SectorDto
import id.esseckers.pursuitofwind.contract.SpotDto
import id.esseckers.pursuitofwind.contract.SpotForecastDto
import id.esseckers.pursuitofwind.contract.SpotListDto
import id.esseckers.pursuitofwind.contract.SpotUpdateDto
import id.esseckers.pursuitofwind.contract.WindAnswerDto
import id.esseckers.pursuitofwind.data.fake.internal.PlaceForecasts
import id.esseckers.pursuitofwind.data.fake.internal.RiderSpot
import id.esseckers.pursuitofwind.engine.DecisionEngine
import id.esseckers.pursuitofwind.engine.model.Bearing
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

/** Spots riders add: each rider has their own, with the weather of its place. */
class RiderSpotsTest {
    @Test
    fun `a new rider has no spots and one they add is theirs with a forecast`() =
        runTest {
            val driver = fakeDriver()
            val alex = driver.signIn()

            assertEquals(emptyList(), driver.spots(alex))
            val added = driver.add(alex)
            val forecast =
                driver
                    .get(ApiRoute.GET_SPOT_FORECAST, added.id, token = alex, query = mapOf("hours" to "24"))
                    .decode(SpotForecastDto.serializer())

            assertEquals(listOf(added), driver.spots(alex))
            assertEquals("Europe/Berlin", added.timeZone)
            assertEquals(SANDBANK.driveMinutes, added.driveMinutes)
            assertEquals(24, forecast.hours.size)
        }

    @Test
    fun `a spot of another rider is not there to see or change or delete`() =
        runTest {
            val driver = fakeDriver()
            val alex = driver.signIn(installation = 1)
            val jonas = driver.signIn(installation = 2)
            val added = driver.add(alex)

            val answers =
                listOf(
                    driver.call(ApiRoute.GET_SPOT_FORECAST, added.id, token = jonas),
                    driver.send(ApiRoute.UPDATE_SPOT, added.id, token = jonas, value = MOVED),
                    driver.call(ApiRoute.DELETE_SPOT, added.id, token = jonas),
                )

            assertEquals(emptyList(), driver.spots(jonas))
            assertEquals(listOf(404, 404, 404), answers.map { it.status })
            assertEquals(setOf(ProblemCode.NOT_FOUND), answers.map { it.problem().code }.toSet())
            assertEquals(listOf(added), driver.spots(alex))
        }

    @Test
    fun `a deleted spot is gone with its forecast and its id is not given out again`() =
        runTest {
            val driver = fakeDriver()
            val alex = driver.signIn()
            val added = driver.add(alex)

            val deleted = driver.call(ApiRoute.DELETE_SPOT, added.id, token = alex)
            val again = driver.add(alex)

            assertEquals(204, deleted.status)
            assertEquals(404, driver.call(ApiRoute.GET_SPOT_FORECAST, added.id, token = alex).status)
            assertEquals(404, driver.call(ApiRoute.DELETE_SPOT, added.id, token = alex).status)
            assertNotEquals(added.id, again.id)
            assertEquals(listOf(again), driver.spots(alex))
        }

    @Test
    fun `a moved spot keeps its id and gets the sectors of its new water and the weather of its new place`() =
        runTest {
            val driver = fakeDriver()
            val alex = driver.signIn()
            val added = driver.add(alex)
            val northern = driver.meanTemperature(added.id, alex)

            val update = SpotUpdateDto("Mistral Beach", MEDITERRANEAN, EAST, driveMinutes = 90)
            val moved = driver.send(ApiRoute.UPDATE_SPOT, added.id, token = alex, value = update).decode(SpotDto.serializer())
            val southern = driver.meanTemperature(added.id, alex)

            val sectors = DecisionEngine.sectorsFacing(Bearing(EAST))
            assertEquals(added.id, moved.id)
            assertEquals(added.timeZone, moved.timeZone)
            assertEquals(EAST, moved.waterBearingDeg)
            assertEquals(90, moved.driveMinutes)
            assertEquals(listOf(SectorDto(sectors.rideable.from.degrees, sectors.rideable.to.degrees)), moved.rideableSectors)
            assertEquals(listOf(SectorDto(sectors.danger.from.degrees, sectors.danger.to.degrees)), moved.dangerSectors)
            assertTrue(southern > northern + 2.0, "$northern °C in the north, $southern °C in the south")
        }

    @Test
    fun `a later report about the same window takes the place of the earlier`() =
        runTest {
            val driver = fakeDriver()
            val spot = RiderSpot("usr_0001", driver.add(driver.signIn()), PlaceForecasts.profile(SANDBANK.location, seed = 1))
            val nextDay = WIND_REPORT.copy(windowStart = WIND_REPORT.windowStart + 1.days, windowEnd = WIND_REPORT.windowEnd + 1.days)
            val changed = WIND_REPORT.copy(answer = WindAnswerDto.STRONGER)

            assertEquals(listOf(nextDay, changed), listOf(WIND_REPORT, nextDay, changed).fold(spot, RiderSpot::with).windReports)
        }

    @Test
    fun `a name is stored as sent and needs a character that is not a space`() =
        runTest {
            val driver = fakeDriver()
            val alex = driver.signIn()

            suspend fun add(name: String) = driver.send(ApiRoute.CREATE_SPOT, token = alex, value = SANDBANK.copy(name = name))

            assertEquals("  Dunes ", add("  Dunes ").decode(SpotDto.serializer()).name)
            assertEquals(201, add("🪁".repeat(40)).status)
            assertEquals(422, add("🪁".repeat(41)).status)
            assertEquals(422, add(" ").status)
            // A no-break space is a space for the spec's pattern too.
            assertEquals(422, add("\u00A0").status)
        }

    @Test
    fun `the same place always gets the same weather and the south is warmer`() {
        val sandbank = SANDBANK.location
        val fourMetresOff = GeoPointDto(sandbank.lat + 0.00004, sandbank.lon)

        assertEquals(PlaceForecasts.profile(sandbank, seed = 1), PlaceForecasts.profile(sandbank, seed = 1))
        assertEquals(PlaceForecasts.profile(sandbank, seed = 1), PlaceForecasts.profile(fourMetresOff, seed = 1))
        assertNotEquals(PlaceForecasts.profile(sandbank, seed = 1), PlaceForecasts.profile(MEDITERRANEAN, seed = 1))
        assertTrue(PlaceForecasts.profile(MEDITERRANEAN, seed = 1).temperatureC > PlaceForecasts.profile(sandbank, seed = 1).temperatureC)
    }

    private suspend fun FakeApiDriver.add(token: String): SpotDto =
        send(ApiRoute.CREATE_SPOT, token = token, value = SANDBANK).decode(SpotDto.serializer())

    private suspend fun FakeApiDriver.spots(token: String): List<SpotDto> =
        call(ApiRoute.LIST_SPOTS, token = token).decode(SpotListDto.serializer()).items

    /** The mean temperature of the next day at [spotId], as the fake forecasts it. */
    private suspend fun FakeApiDriver.meanTemperature(
        spotId: String,
        token: String,
    ): Double =
        get(ApiRoute.GET_SPOT_FORECAST, spotId, token = token, query = mapOf("hours" to "24"))
            .decode(SpotForecastDto.serializer())
            .hours
            .map { it.temperatureC }
            .average()

    private companion object {
        val MEDITERRANEAN = GeoPointDto(43.3, 5.4)
        const val EAST = 70.0
    }
}
