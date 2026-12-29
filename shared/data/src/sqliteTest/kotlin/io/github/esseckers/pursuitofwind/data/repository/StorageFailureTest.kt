package io.github.esseckers.pursuitofwind.data.repository

import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.AppLanguage
import io.github.esseckers.pursuitofwind.data.model.WindUnit
import io.github.esseckers.pursuitofwind.data.model.errorOrNull
import io.github.esseckers.pursuitofwind.data.model.outcomeOf
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes

/**
 * A device whose own storage fails says so, and does not send a change it cannot keep; a change the server made is not
 * reported as failed because only keeping the answer failed.
 */
class StorageFailureTest {
    @Test
    fun `a full disk is a storage failure and not a lost connection`() =
        runTest {
            world {
                val alex = device()
                alex.profiles.refresh().value()
                alex.disk.full = true

                assertEquals(AppError.Storage, alex.preferences.setLanguage(AppLanguage.RUSSIAN).errorOrNull())
                assertEquals(AppError.Storage, alex.profiles.refresh().errorOrNull())
            }
        }

    @Test
    fun `a settings file that cannot be read is a storage failure`() =
        runTest {
            world {
                val alex = device()
                alex.profiles.refresh().value()
                alex.disk.unreadable = true

                assertEquals(AppError.Storage, outcomeOf { alex.profiles.profile.first() }.errorOrNull())
                assertEquals(AppError.Storage, outcomeOf { alex.preferences.language.first() }.errorOrNull())
            }
        }

    @Test
    fun `changes the server made on a full disk succeed once and the next sync caches them`() =
        runTest {
            world {
                val alex = device()
                alex.spots.refreshMySpots().value()
                alex.disk.full = true

                val followed = alex.spots.follow(SpotId("salt-lagoon"), drive = 60.minutes, favorite = true).value()
                assertEquals(
                    WindUnit.BEAUFORT,
                    alex.profiles
                        .save(ALEX.copy(windUnit = WindUnit.BEAUFORT))
                        .value()
                        .windUnit,
                )

                alex.disk.full = false
                alex.spots.refreshMySpots().value()
                alex.profiles.refresh().value()
                assertEquals(
                    listOf(followed),
                    alex.spots.mySpots
                        .first()
                        .value,
                )
                assertEquals(
                    WindUnit.BEAUFORT,
                    alex.profiles.profile
                        .first()
                        .value
                        ?.windUnit,
                )
            }
        }
}
