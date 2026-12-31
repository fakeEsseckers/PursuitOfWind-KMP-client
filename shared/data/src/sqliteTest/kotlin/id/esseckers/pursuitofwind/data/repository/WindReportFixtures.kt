package id.esseckers.pursuitofwind.data.repository

import id.esseckers.pursuitofwind.contract.ContractJson
import id.esseckers.pursuitofwind.contract.WindReportDto
import id.esseckers.pursuitofwind.data.fake.THURSDAY_MORNING
import id.esseckers.pursuitofwind.data.model.PlannedSession
import id.esseckers.pursuitofwind.data.network.forwardingEngine
import id.esseckers.pursuitofwind.engine.model.SpotId
import id.esseckers.pursuitofwind.engine.model.WindSpeed
import io.ktor.client.engine.HttpClientEngine
import io.ktor.client.engine.mock.respondError
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import kotlinx.coroutines.test.TestScope
import kotlin.time.Duration.Companion.hours

/** A session on Thursday at the first spot a rider adds, to be asked about once it is over. */
internal val sandbank =
    PlannedSession(
        spotId = SpotId("spt_0001"),
        start = THURSDAY_MORNING + 3.hours,
        end = THURSDAY_MORNING + 8.hours,
        windLow = WindSpeed(8.23),
        windHigh = WindSpeed(10.81),
        askAt = THURSDAY_MORNING + 8.hours,
    )

/** An engine to the world's server that notes each report the server has taken in [sent]; [fails] get a `500`. */
internal fun World.recording(
    scope: TestScope,
    sent: MutableList<WindReportDto>,
    fails: suspend (HttpRequestData) -> Boolean = { false },
): HttpClientEngine =
    scope.forwardingEngine(server) { request, forward ->
        val answer = if (fails(request)) respondError(HttpStatusCode.InternalServerError) else forward()
        answer.also {
            if (request.url.encodedPath.endsWith("/wind-reports") && it.statusCode.isSuccess()) {
                sent += ContractJson.decodeFromString(WindReportDto.serializer(), request.body.toByteArray().decodeToString())
            }
        }
    }
