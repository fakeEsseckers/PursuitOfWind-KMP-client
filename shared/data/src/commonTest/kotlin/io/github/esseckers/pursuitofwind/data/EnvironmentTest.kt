package io.github.esseckers.pursuitofwind.data

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** A build always talks to a server; one without an address fails at the start and says so. */
class EnvironmentTest {
    @Test
    fun `a build without a server address fails and says what is missing`() {
        listOf(null, "", "  ").forEach { address ->
            val failure = assertFailsWith<IllegalStateException>(address.toString()) { Environment.of(address) }
            assertTrue("without a server address" in failure.message.orEmpty())
        }
    }

    @Test
    fun `a build with a server address talks to that server`() {
        assertEquals(Environment.Remote("https://api.example.com"), Environment.of("https://api.example.com"))
        assertEquals(Environment.Remote("http://10.0.2.2:8080"), Environment.of(" http://10.0.2.2:8080 "))
    }

    @Test
    fun `the server address is an origin and nothing more`() {
        val notOrigins =
            listOf("api.example.com", "https://", "https://api.example.com/", "https://api.example.com/v1", "ftp://api.example.com")

        notOrigins.forEach { assertFailsWith<IllegalArgumentException>(it) { Environment.of(it) } }
    }

    @Test
    fun `a server keeps its data apart from the fake backend's`() {
        assertNotEquals(Environment.Fake.storageName, Environment.Remote("https://api.example.com").storageName)
    }
}
