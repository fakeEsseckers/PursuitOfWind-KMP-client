package io.github.esseckers.pursuitofwind.contract

import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Instant

class ContractJsonTest {
    private val profile =
        RiderProfileDto(
            displayName = "Alex",
            weightKg = 80.0,
            level = SkillLevelDto.INTERMEDIATE,
            quiverM2 = listOf(7.0, 9.0, 12.0),
            minSessionMinutes = 120,
            maxDriveMinutes = 180,
            windUnit = WindUnitDto.KNOTS,
        )

    @Test
    fun `absent optional fields are left out instead of sent as null`() {
        val json = ContractJson.encodeToJsonElement(RiderProfileDto.serializer(), profile).jsonObject

        assertFalse("minWindMps" in json)
        assertFalse("maxWindMps" in json)
        assertEquals("INTERMEDIATE", json.getValue("level").jsonPrimitive.content)
        assertEquals(profile, ContractJson.decodeFromJsonElement(RiderProfileDto.serializer(), json))
    }

    @Test
    fun `unknown fields from a newer server are ignored`() {
        val body =
            """
            {"userId":"usr_alex","accessToken":"a","refreshToken":"r","accessTokenExpiresAt":"2026-07-16T07:00:00Z","scope":"x"}
            """.trimIndent()

        val tokens = ContractJson.decodeFromString(AuthTokensDto.serializer(), body)

        assertEquals(Instant.parse("2026-07-16T07:00:00Z"), tokens.accessTokenExpiresAt)
    }

    @Test
    fun `timestamps are written as ISO-8601 UTC`() {
        val tokens = AuthTokensDto("usr_alex", "at", "rt", Instant.parse("2026-05-02T09:15:00Z"))

        val json = ContractJson.encodeToJsonElement(AuthTokensDto.serializer(), tokens).jsonObject

        assertEquals("2026-05-02T09:15:00Z", json.getValue("accessTokenExpiresAt").jsonPrimitive.content)
    }
}
