package io.github.esseckers.pursuitofwind.data.fake

import io.github.esseckers.pursuitofwind.contract.GeoPointDto
import io.github.esseckers.pursuitofwind.contract.SectorDto
import io.github.esseckers.pursuitofwind.contract.SpotDto
import kotlin.time.Instant

/**
 * Initial state of the fake server. Everything the fake generates later (ids, tokens, flaky failures) comes
 * from [randomSeed], so the same seed, clock and requests always give the same responses.
 *
 * A seed is checked when it is built, so a broken seed fails at once instead of serving invalid responses.
 */
public data class Seed(
    val spots: List<SeedSpot>,
    val randomSeed: Long = 1,
) {
    init {
        requireUnique("spot id", spots.map { it.spot.id })
    }

    public companion object {
        /**
         * Five fictional spots on the German coast and inland, added by other riders. A new user starts with no profile
         * and no followed spot. The seeded spots keep sectors drawn by hand; spots riders add get theirs from the
         * direction of their water.
         */
        public fun default(): Seed = Seed(spots = DEFAULT_SPOTS)
    }
}

/** A spot of the catalog and the weather the fake makes for it; spots riders add get one from their place too. */
public data class SeedSpot(
    val spot: SpotDto,
    val forecast: ForecastProfile,
)

private fun requireUnique(
    what: String,
    values: List<String>,
) {
    val duplicates =
        values
            .groupingBy { it }
            .eachCount()
            .filterValues { it > 1 }
            .keys
    require(duplicates.isEmpty()) { "Duplicate $what: $duplicates" }
}

private fun spot(
    id: String,
    name: String,
    place: Place,
    rideable: List<SectorDto>,
    danger: List<SectorDto> = emptyList(),
) = SpotDto(id, name, place.location, "Europe/Berlin", rideable, danger, place.waterBearingDeg, place.addedBy, place.addedAt)

/** Where a seeded spot is, where its water lies, and which rider added it when. */
private data class Place(
    val location: GeoPointDto,
    val waterBearingDeg: Double,
    val addedBy: String,
    val addedAt: Instant,
)

/** How much a new model run moves the wind three days out, like a real forecast update: a few knots, a few degrees. */
internal const val LIVE_DRIFT_KN: Double = 4.0
internal const val LIVE_DRIFT_DEG: Double = 15.0

private val DEFAULT_SPOTS: List<SeedSpot> =
    listOf(
        SeedSpot(
            spot(
                "nordstrand-bay",
                "Nordstrand Bay",
                Place(
                    GeoPointDto(54.4936, 8.8131),
                    waterBearingDeg = 240.0,
                    addedBy = "usr_andrei",
                    addedAt = Instant.parse("2026-04-11T09:20:00Z"),
                ),
                listOf(SectorDto(180.0, 300.0)),
                listOf(SectorDto(60.0, 150.0)),
            ),
            ForecastProfile(
                meanKn = 15.0,
                swingKn = 6.0,
                swingPeriodHours = 96,
                seaBreezeKn = 3.0,
                bearingDeg = 240.0,
                bearingSwingDeg = 40.0,
                gustFactor = 0.32,
                modelSpreadKn = 2.0,
                noiseKn = 1.5,
                rainyShare = 0.12,
                temperatureC = 17.0,
                runDriftKn = LIVE_DRIFT_KN,
                runDriftDeg = LIVE_DRIFT_DEG,
            ),
        ),
        SeedSpot(
            spot(
                "salt-lagoon",
                "Salt Lagoon",
                Place(
                    GeoPointDto(53.0712, 8.2156),
                    waterBearingDeg = 270.0,
                    addedBy = "usr_mira",
                    addedAt = Instant.parse("2026-05-03T16:45:00Z"),
                ),
                listOf(SectorDto(200.0, 340.0)),
            ),
            ForecastProfile(
                meanKn = 14.0,
                swingKn = 5.0,
                swingPeriodHours = 110,
                seaBreezeKn = 2.5,
                bearingDeg = 260.0,
                bearingSwingDeg = 35.0,
                gustFactor = 0.3,
                modelSpreadKn = 2.5,
                noiseKn = 1.5,
                rainyShare = 0.15,
                temperatureC = 16.0,
                runDriftKn = LIVE_DRIFT_KN,
                runDriftDeg = LIVE_DRIFT_DEG,
            ),
        ),
        SeedSpot(
            spot(
                "lake-weiss",
                "Lake Weiss",
                Place(
                    GeoPointDto(52.4123, 11.6274),
                    waterBearingDeg = 270.0,
                    addedBy = "usr_jonas",
                    addedAt = Instant.parse("2026-05-24T11:10:00Z"),
                ),
                listOf(SectorDto(220.0, 320.0)),
            ),
            ForecastProfile(
                meanKn = 11.0,
                swingKn = 5.0,
                swingPeriodHours = 96,
                seaBreezeKn = 1.5,
                bearingDeg = 250.0,
                bearingSwingDeg = 50.0,
                gustFactor = 0.4,
                modelSpreadKn = 3.0,
                noiseKn = 2.0,
                rainyShare = 0.18,
                temperatureC = 18.0,
                runDriftKn = LIVE_DRIFT_KN,
                runDriftDeg = LIVE_DRIFT_DEG,
            ),
        ),
        SeedSpot(
            spot(
                "dune-point",
                "Dune Point",
                Place(
                    GeoPointDto(55.0157, 8.4352),
                    waterBearingDeg = 300.0,
                    addedBy = "usr_andrei",
                    addedAt = Instant.parse("2026-06-14T08:30:00Z"),
                ),
                listOf(SectorDto(230.0, 20.0)),
                listOf(SectorDto(90.0, 180.0)),
            ),
            ForecastProfile(
                meanKn = 17.0,
                swingKn = 7.0,
                swingPeriodHours = 120,
                seaBreezeKn = 2.0,
                bearingDeg = 270.0,
                bearingSwingDeg = 45.0,
                gustFactor = 0.3,
                modelSpreadKn = 2.0,
                noiseKn = 1.5,
                rainyShare = 0.15,
                temperatureC = 15.0,
                runDriftKn = LIVE_DRIFT_KN,
                runDriftDeg = LIVE_DRIFT_DEG,
            ),
        ),
        SeedSpot(
            spot(
                "harbor-flats",
                "Harbor Flats",
                Place(
                    GeoPointDto(54.3225, 10.1394),
                    waterBearingDeg = 75.0,
                    addedBy = "usr_mira",
                    addedAt = Instant.parse("2026-07-02T17:05:00Z"),
                ),
                listOf(SectorDto(30.0, 120.0)),
                listOf(SectorDto(200.0, 290.0)),
            ),
            ForecastProfile(
                meanKn = 12.0,
                swingKn = 6.0,
                swingPeriodHours = 84,
                seaBreezeKn = 2.0,
                bearingDeg = 80.0,
                bearingSwingDeg = 60.0,
                gustFactor = 0.35,
                modelSpreadKn = 2.5,
                noiseKn = 2.0,
                rainyShare = 0.2,
                temperatureC = 16.0,
                runDriftKn = LIVE_DRIFT_KN,
                runDriftDeg = LIVE_DRIFT_DEG,
            ),
        ),
    )
