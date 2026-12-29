package io.github.esseckers.pursuitofwind.data.repository

import io.github.esseckers.pursuitofwind.data.fake.NetworkMode
import io.github.esseckers.pursuitofwind.data.fake.THURSDAY_MORNING
import io.github.esseckers.pursuitofwind.data.model.AppError
import io.github.esseckers.pursuitofwind.data.model.AppLanguage
import io.github.esseckers.pursuitofwind.data.model.Cached
import io.github.esseckers.pursuitofwind.data.model.errorOrNull
import io.github.esseckers.pursuitofwind.engine.model.RidingHours
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals

class ProfileRepositoryTest {
    @Test
    fun `a new rider has no profile until one is saved`() =
        runTest {
            world {
                val alex = device()

                val neverFetched = alex.profiles.profile.first()
                alex.profiles.refresh().value()
                val fetched = alex.profiles.profile.first()
                alex.profiles.save(ALEX).value()

                assertEquals(Cached(null, null), neverFetched)
                assertEquals(Cached(null, THURSDAY_MORNING), fetched)
                assertEquals(
                    ALEX,
                    alex.profiles.profile
                        .first()
                        .value,
                )
            }
        }

    @Test
    fun `riding hours are saved and come back from the server`() =
        runTest {
            world {
                val alex = device()
                val early = ALEX.copy(own = ALEX.own.copy(ridingHours = RidingHours(fromHour = 6, toHour = 14)))

                alex.profiles.save(early).value()
                alex.profiles.refresh().value()

                assertEquals(
                    RidingHours(fromHour = 6, toHour = 14),
                    alex.profiles.profile
                        .first()
                        .value
                        ?.rider
                        ?.ridingHours,
                )
            }
        }

    @Test
    fun `the language is a choice of the device that a new owner of the cache keeps`() =
        runTest {
            world {
                val alex = device()

                assertEquals(AppLanguage.SYSTEM, alex.preferences.language.first())
                alex.preferences.setLanguage(AppLanguage.RUSSIAN).value()
                alex.profiles.save(ALEX).value()
                alex.settings.switchOwner("usr_9999")

                assertEquals(AppLanguage.RUSSIAN, alex.preferences.language.first())
                assertEquals(
                    null,
                    alex.profiles.profile
                        .first()
                        .value,
                )
                alex.preferences.setLanguage(AppLanguage.SYSTEM).value()
                assertEquals(AppLanguage.SYSTEM, alex.preferences.language.first())
            }
        }

    @Test
    fun `offline the cached profile stays and the refresh reports Network`() =
        runTest {
            world {
                val alex = device()
                alex.profiles.save(ALEX).value()
                server.networkMode = NetworkMode.OFFLINE

                val result = alex.profiles.refresh()

                assertEquals(AppError.Network, result.errorOrNull())
                assertEquals(
                    ALEX,
                    alex.profiles.profile
                        .first()
                        .value,
                )
            }
        }
}
