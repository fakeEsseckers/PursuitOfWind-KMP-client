package io.github.esseckers.pursuitofwind.contract

import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ProblemDtoTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun `decodes a problem body from the API`() {
        val body =
            """
            {
              "type": "/problems/validation-failed",
              "title": "Request is not valid",
              "status": 422,
              "code": "VALIDATION_FAILED",
              "detail": "weightKg must be between 30 and 200.",
              "instance": "/v1/me/profile"
            }
            """.trimIndent()

        val problem = json.decodeFromString<ProblemDto>(body)

        assertEquals(422, problem.status)
        assertEquals("VALIDATION_FAILED", problem.code)
        assertEquals("weightKg must be between 30 and 200.", problem.detail)
        assertEquals("/v1/me/profile", problem.instance)
    }

    @Test
    fun `optional fields survive a round trip`() {
        val problem = ProblemDto(type = "/problems/unauthorized", title = "Unauthorized", status = 401, code = "UNAUTHORIZED")

        val decoded = json.decodeFromString<ProblemDto>(json.encodeToString(ProblemDto.serializer(), problem))

        assertEquals(problem, decoded)
        assertNull(decoded.detail)
        assertNull(decoded.instance)
    }
}
