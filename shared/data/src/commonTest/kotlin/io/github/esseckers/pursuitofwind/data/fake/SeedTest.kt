package io.github.esseckers.pursuitofwind.data.fake

import kotlin.test.Test
import kotlin.test.assertFailsWith

class SeedTest {
    @Test
    fun `spot ids are unique`() {
        val default = Seed.default()

        assertFailsWith<IllegalArgumentException> { default.copy(spots = default.spots + default.spots.first()) }
    }
}
