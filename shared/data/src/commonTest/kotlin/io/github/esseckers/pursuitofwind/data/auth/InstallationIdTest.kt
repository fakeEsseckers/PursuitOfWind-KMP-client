package io.github.esseckers.pursuitofwind.data.auth

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlin.uuid.Uuid

class InstallationIdTest {
    private val androidId = "3f9a1c0e5b7d2468"

    @Test
    fun `the same device id always gives the same id`() {
        assertEquals(InstallationId.derive(androidId), InstallationId.derive(androidId))
    }

    @Test
    fun `the result is a well-formed UUID of version 8 and the RFC variant`() {
        val id = InstallationId.derive(androidId)

        assertTrue(UUID_TEXT.matches(id), id)
        assertEquals(id, Uuid.parse(id).toString())
        assertEquals('8', id[14])
        assertTrue(id[19] in "89ab", id)
    }

    @Test
    fun `different device ids give different ids`() {
        val ids = listOf("3f9a1c0e5b7d2468", "3f9a1c0e5b7d2469", "0000000000000000", "a").map(InstallationId::derive)

        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun `the derivation is pinned so a change of it is noticed`() {
        // Worked out apart from the code with Python's hashlib: the first 16 bytes of SHA-256 over the prefix and the value,
        // byte 6 = (b & 0x0f) | 0x80 (version 8), byte 8 = (b & 0x3f) | 0x80 (RFC variant).
        assertEquals("0e74aa2e-9630-83ce-bb65-607947c3e322", InstallationId.derive(androidId))
    }

    @Test
    fun `the random source gives a new valid UUID each time`() {
        val first = RandomInstallationIdSource.newId()

        assertTrue(UUID_TEXT.matches(first))
        assertNotEquals(first, RandomInstallationIdSource.newId())
    }

    @Test
    fun `a usable device id derives and the same one twice gives the same id`() {
        val source = DeviceInstallationIdSource({ androidId }, fallback = { "fallback" })

        assertEquals(InstallationId.derive(androidId), source.newId())
        assertEquals(source.newId(), source.newId())
    }

    @Test
    fun `no value or a blank one or a shared constant or zeros or a failing read fall back`() {
        val reads: List<() -> String?> =
            listOf(
                { null },
                { "" },
                { "  " },
                { "9774d56d682e549c" },
                { "0000000000000000" },
                { "0" },
                { error("no setting") },
            )

        reads.forEach { assertEquals("fallback", DeviceInstallationIdSource(it, fallback = { "fallback" }).newId()) }
    }

    @Test
    fun `a short legacy value is still used`() {
        assertEquals(InstallationId.derive("abc123"), DeviceInstallationIdSource({ "abc123" }, fallback = { "fallback" }).newId())
    }

    private companion object {
        val UUID_TEXT = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
    }
}
