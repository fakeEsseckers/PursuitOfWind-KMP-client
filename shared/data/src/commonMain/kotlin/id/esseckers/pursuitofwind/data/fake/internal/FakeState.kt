package id.esseckers.pursuitofwind.data.fake.internal

import id.esseckers.pursuitofwind.contract.RiderProfileDto
import id.esseckers.pursuitofwind.contract.SpotDto
import id.esseckers.pursuitofwind.contract.WindReportDto
import id.esseckers.pursuitofwind.data.fake.ForecastProfile
import id.esseckers.pursuitofwind.data.fake.Seed
import kotlin.random.Random
import kotlin.time.Instant

internal data class AccessGrant(
    val userId: String,
    val expiresAt: Instant,
)

internal data class IdempotencyScope(
    val userId: String,
    val method: String,
    val path: String,
    val key: String,
)

internal data class StoredResponse(
    val requestBody: String,
    val response: FakeResponse,
    val storedAt: Instant,
)

/** A spot, whose it is, the weather the fake makes for it, and what its rider said about the wind there. */
internal data class RiderSpot(
    val userId: String,
    val spot: SpotDto,
    val weather: ForecastProfile,
    val windReports: List<WindReportDto> = emptyList(),
) {
    /** With [report] in place of an earlier one about the same window. */
    fun with(report: WindReportDto): RiderSpot = copy(windReports = windReports.filterNot { it.windowStart == report.windowStart } + report)
}

/**
 * Everything the fake server knows. Not thread-safe on its own: [id.esseckers.pursuitofwind.data.fake.FakePursuitOfWindServer]
 * handles one request at a time under a mutex.
 */
internal class FakeState(
    seed: Seed,
) {
    /** The user of each installation id. */
    val installations = mutableMapOf<String, String>()
    val accessTokens = mutableMapOf<String, AccessGrant>()
    val refreshTokens = mutableMapOf<String, String>()
    val profiles = mutableMapOf<String, RiderProfileDto>()
    val spots = mutableMapOf<String, RiderSpot>()
    val idempotency = mutableMapOf<IdempotencyScope, StoredResponse>()

    /** The model run last served per spot: each forecast request is the next one. */
    val forecastRuns = mutableMapOf<String, ModelRun>()

    /** The random draws of tokens. */
    private val tokens = Random(seed.randomSeed + TOKEN_STREAM)

    /** The last number given out per id prefix: a user more does not move the ids of spots. */
    private val sequences = mutableMapOf<String, Int>()

    fun nextId(prefix: String): String {
        val number = (sequences[prefix] ?: 0) + 1
        sequences[prefix] = number
        return prefix + "_" + number.toString().padStart(ID_DIGITS, '0')
    }

    /** An unguessable-looking but seeded token. */
    fun newToken(prefix: String): String = nextId(prefix) + "_" + tokens.nextLong().toULong().toString(TOKEN_RADIX)

    private companion object {
        const val ID_DIGITS = 4
        const val TOKEN_RADIX = 36
        const val TOKEN_STREAM = 0x70CE4L
    }
}
