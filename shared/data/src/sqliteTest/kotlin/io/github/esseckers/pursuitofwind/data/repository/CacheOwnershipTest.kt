package io.github.esseckers.pursuitofwind.data.repository

import io.github.esseckers.pursuitofwind.data.model.AppLanguage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Everything in the cache is the user's, so another user starts with none of it. */
class CacheOwnershipTest {
    @Test
    fun `another user starts with every table empty and keeps what is the phone's`() =
        runTest {
            world {
                val alex = device()
                alex.profiles.refresh().value()
                val spot = alex.addSpot()
                alex.spots.refresh().value()
                alex.forecasts.refresh(spot.id).value()
                alex.preferences.setLanguage(AppLanguage.RUSSIAN).value()
                val tables = alex.tables()
                assertEquals(setOf("spots", "forecast_hours", "sync_state"), tables)
                tables.forEach { assertTrue(alex.rows(it) > 0, it) }

                alex.userCache.claimFor("usr_someone_else", newUser = false)

                tables.forEach { assertEquals(0, alex.rows(it), it) }
                assertEquals(
                    null,
                    alex.profiles.profile
                        .first()
                        .updatedAt,
                )
                assertEquals(AppLanguage.RUSSIAN, alex.preferences.language.first())
            }
        }
}
