package io.github.esseckers.pursuitofwind.testing.openapi

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class OpenApiSpecTest {
    private val signIn =
        RecordedRequest(
            "POST",
            "/v1/auth/anonymous",
            "application/json",
            """{"installationId":"1b4e28ba-2fa1-4d2b-883f-0016d3cca427","platform":"ANDROID"}""",
        )
    private val deleteAccount = RecordedRequest("DELETE", "/v1/me", null, "")
    private val getProfile = RecordedRequest("GET", "/v1/me/profile", null, "")
    private val unauthorized = """{"type":"/problems/unauthorized","title":"Unauthorized","status":401,"code":"UNAUTHORIZED"}"""

    @Test
    fun `a documented response passes and an undocumented status fails`() {
        val unknownSpot =
            RecordedResponse(
                status = 404,
                contentType = "application/problem+json",
                headerNames = emptySet(),
                body = """{"type":"/problems/not-found","title":"Not found","status":404,"code":"NOT_FOUND"}""",
            )

        assertEquals(emptyList(), OpenApiSpec.checkResponse(forecast("nordstrand-bay"), unknownSpot))
        assertTrue(
            OpenApiSpec
                .checkResponse(
                    signIn,
                    RecordedResponse(418, "application/json", emptySet(), "{}"),
                ).single()
                .contains("not documented"),
        )
    }

    @Test
    fun `required headers, content types and empty bodies are checked`() {
        val noHeader = RecordedResponse(401, "application/problem+json", emptySet(), unauthorized)
        val wrongType = RecordedResponse(401, "text/plain", setOf("WWW-Authenticate"), unauthorized)

        assertTrue(OpenApiSpec.checkResponse(getProfile, noHeader).single().contains("WWW-Authenticate"))
        assertTrue(OpenApiSpec.checkResponse(getProfile, wrongType).single().contains("content type"))
        assertTrue(OpenApiSpec.checkResponse(deleteAccount, RecordedResponse(204, null, emptySet(), "{}")).single().contains("no body"))
    }

    @Test
    fun `request bodies are validated against their schema`() {
        val problems = OpenApiSpec.checkRequest(signIn.copy(body = """{"installationId":"one","platform":"ANDROID"}"""))

        assertTrue(problems.isNotEmpty() && problems.all { "installationId" in it }, problems.toString())
        assertEquals(emptyList(), OpenApiSpec.checkRequest(signIn))
    }

    @Test
    fun `path, query and header parameters are validated against their schema`() {
        assertEquals(emptyList(), OpenApiSpec.checkRequest(forecast("nordstrand-bay", "from" to "2026-07-18T00:00:00Z", "hours" to "72")))
        assertTrue(OpenApiSpec.checkRequest(forecast("nordstrand-bay", "hours" to "0")).single().contains("hours"))
        assertTrue(OpenApiSpec.checkRequest(forecast("nordstrand-bay", "hours" to "ten")).single().contains("hours"))
        assertTrue(OpenApiSpec.checkRequest(forecast("nordstrand bay")).single().contains("spotId"))
        assertTrue(OpenApiSpec.checkRequest(forecast("nordstrand-bay").copy(parameters = emptyMap())).single().contains("missing"))
        assertTrue(
            OpenApiSpec
                .checkRequest(
                    deleteAccount.copy(parameters = mapOf("idempotency-key" to "again")),
                ).single()
                .contains("Idempotency-Key"),
        )
    }

    private fun forecast(
        spotId: String,
        vararg query: Pair<String, String>,
    ) = RecordedRequest("GET", "/v1/spots/{spotId}/forecast", null, "", mapOf("spotId" to spotId) + query)
}
