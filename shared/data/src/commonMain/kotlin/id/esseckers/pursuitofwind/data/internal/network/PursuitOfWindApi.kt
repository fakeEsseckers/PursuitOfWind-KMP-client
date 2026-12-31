package id.esseckers.pursuitofwind.data.internal.network

import id.esseckers.pursuitofwind.contract.ApiHeaders
import id.esseckers.pursuitofwind.contract.ApiRoute
import id.esseckers.pursuitofwind.contract.CreateSpotRequestDto
import id.esseckers.pursuitofwind.contract.RiderProfileDto
import id.esseckers.pursuitofwind.contract.SpotDto
import id.esseckers.pursuitofwind.contract.SpotForecastDto
import id.esseckers.pursuitofwind.contract.SpotListDto
import id.esseckers.pursuitofwind.contract.SpotUpdateDto
import id.esseckers.pursuitofwind.contract.WindReportDto
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlin.time.Instant

/**
 * The authenticated operations of `api/openapi.yaml`, one function each, on DTOs. Failures throw [ApiException] or the
 * engine's exception; repositories turn both into `AppError`s. Mutations take an `Idempotency-Key` that the caller
 * creates once per user action, so a retry of the same action is answered from the server's record.
 */
@Suppress("TooManyFunctions") // One function per operation of the contract.
internal class PursuitOfWindApi(
    private val client: HttpClient,
) {
    /**
     * Deletes the account of the signed-in user (`DELETE /v1/me`). The server stores nothing under [key] (the user is
     * gone with their keys); it is sent so that a lost answer is retried, which ends in `204` either way (see
     * `AccountRepository.deleteAccount`).
     */
    suspend fun deleteAccount(key: String) {
        send(ApiRoute.DELETE_ACCOUNT, key = key).ok()
    }

    /** Null when the rider has not saved a profile yet (`404`). */
    suspend fun profile(): RiderProfileDto? {
        val response = send(ApiRoute.GET_PROFILE)
        return if (response.status.value == NOT_FOUND) null else response.ok().body()
    }

    suspend fun putProfile(
        profile: RiderProfileDto,
        key: String,
    ): RiderProfileDto = send(ApiRoute.PUT_PROFILE, key = key) { json(profile) }.ok().body()

    suspend fun spots(): SpotListDto = send(ApiRoute.LIST_SPOTS).ok().body()

    suspend fun createSpot(
        request: CreateSpotRequestDto,
        key: String,
    ): SpotDto = send(ApiRoute.CREATE_SPOT, key = key) { json(request) }.ok().body()

    suspend fun updateSpot(
        spotId: String,
        update: SpotUpdateDto,
        key: String,
    ): SpotDto = send(ApiRoute.UPDATE_SPOT, spotId, key = key) { json(update) }.ok().body()

    suspend fun deleteSpot(
        spotId: String,
        key: String,
    ) {
        send(ApiRoute.DELETE_SPOT, spotId, key = key).ok()
    }

    suspend fun forecast(
        spotId: String,
        from: Instant,
        hours: Int,
    ): SpotForecastDto =
        send(ApiRoute.GET_SPOT_FORECAST, spotId) {
            parameter("from", from.toString())
            parameter("hours", hours)
        }.ok().body()

    suspend fun reportWind(
        spotId: String,
        report: WindReportDto,
        key: String,
    ) {
        send(ApiRoute.REPORT_WIND, spotId, key = key) { json(report) }.ok()
    }

    private suspend fun send(
        route: ApiRoute,
        vararg pathParameters: String,
        key: String? = null,
        configure: HttpRequestBuilder.() -> Unit = {},
    ): HttpResponse =
        client.request(route.pathWith(*pathParameters)) {
            method = HttpMethod.parse(route.method)
            key?.let { header(ApiHeaders.IDEMPOTENCY_KEY, it) }
            configure()
        }

    private suspend fun HttpResponse.ok(): HttpResponse = if (status.isSuccess()) this else throw ApiException.from(this)

    private inline fun <reified T> HttpRequestBuilder.json(body: T) {
        contentType(ContentType.Application.Json)
        setBody(body)
    }

    private companion object {
        const val NOT_FOUND = 404
    }
}
