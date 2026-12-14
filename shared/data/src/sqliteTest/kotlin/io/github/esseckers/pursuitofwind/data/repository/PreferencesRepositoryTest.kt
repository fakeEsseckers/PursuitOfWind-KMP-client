package io.github.esseckers.pursuitofwind.data.repository

import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class PreferencesRepositoryTest {
    @Test
    fun `the location question is claimed once and a new owner of the cache does not get it back`() =
        runTest {
            world {
                val alex = device()

                assertEquals(true, alex.preferences.claimLocationAsk().value())
                assertEquals(false, alex.preferences.claimLocationAsk().value())
                alex.settings.switchOwner("usr_9999")

                assertEquals(false, alex.preferences.claimLocationAsk().value())
            }
        }
}
