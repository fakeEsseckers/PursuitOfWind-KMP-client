package io.github.esseckers.pursuitofwind.app.navigation

import io.github.esseckers.pursuitofwind.core.link.AppLink
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PendingLinksTest {
    private val nordstrand = AppLink.Spot("nordstrand-bay")
    private val lagoon = AppLink.Spot("salt-lagoon")

    @Test
    fun `a link the app knows waits until it is opened`() {
        val links = PendingLinks()

        assertTrue(links.open(nordstrand.uri))
        assertEquals(nordstrand, links.link.value)
        links.opened(nordstrand)
        assertNull(links.link.value)
    }

    @Test
    fun `anything else is refused and leaves the waiting link alone`() {
        val links = PendingLinks()
        links.open(nordstrand.uri)

        assertFalse(links.open("pursuitofwind://demo/saturday-on"))
        assertFalse(links.open("https://example.com/spot/nordstrand-bay"))
        assertEquals(nordstrand, links.link.value)
    }

    @Test
    fun `a newer link takes the place of the one that waits and is not cleared with it`() {
        val links = PendingLinks()
        links.open(nordstrand.uri)
        links.open(lagoon.uri)

        // The first link was being opened when the second one came in.
        links.opened(nordstrand)

        assertEquals(lagoon, links.link.value)
    }
}
