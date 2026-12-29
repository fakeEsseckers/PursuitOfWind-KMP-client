package io.github.esseckers.pursuitofwind.app

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A link handed over before the app's graph exists is kept once, and only when the app knows it. */
class EarlyLinkTest {
    @Test
    fun `a link the app knows is kept and handed on once`() {
        assertTrue(EarlyLink.keep("pursuitofwind://spot/nordstrand-bay"))

        assertEquals("pursuitofwind://spot/nordstrand-bay", EarlyLink.take())
        assertNull(EarlyLink.take())
    }

    @Test
    fun `anything else is not kept`() {
        assertFalse(EarlyLink.keep("https://example.com/spot/nordstrand-bay"))

        assertNull(EarlyLink.take())
    }
}
