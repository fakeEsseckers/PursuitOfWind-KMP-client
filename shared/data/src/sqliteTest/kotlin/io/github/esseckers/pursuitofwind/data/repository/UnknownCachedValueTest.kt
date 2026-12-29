package io.github.esseckers.pursuitofwind.data.repository

import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.esseckers.pursuitofwind.data.model.WindUnit
import io.github.esseckers.pursuitofwind.engine.model.RidingHours
import io.github.esseckers.pursuitofwind.engine.model.SkillLevel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull

/** A cache written by another version of the app still reads: a newer one after a downgrade, an older one after an update. */
class UnknownCachedValueTest {
    @Test
    fun `a cached profile with a level and a wind unit this version does not know reads as a beginner in knots`() =
        runTest {
            world {
                val alex = device()
                alex.profiles.save(ALEX.copy(windUnit = WindUnit.METERS_PER_SECOND)).value()
                alex.settingsFile.edit { stored ->
                    val newer = stored[PROFILE]!!.replace("\"INTERMEDIATE\"", "\"PRO\"")
                    stored[PROFILE] = newer.replace("\"METERS_PER_SECOND\"", "\"FURLONGS\"")
                }

                val profile =
                    assertNotNull(
                        alex.profiles.profile
                            .first()
                            .value,
                    )

                assertEquals(SkillLevel.BEGINNER, profile.rider.level)
                assertEquals(WindUnit.KNOTS, profile.windUnit)
                assertEquals(ALEX.rider.weightKg, profile.rider.weightKg)
            }
        }

    @Test
    fun `a cached profile that cannot be read counts as never fetched and the next refresh replaces it`() =
        runTest {
            world {
                val alex = device()
                alex.profiles.save(ALEX).value()
                alex.settingsFile.edit { it[PROFILE] = "{\"weightKg\":" }

                assertEquals(
                    null,
                    alex.profiles.profile
                        .first()
                        .updatedAt,
                )

                alex.profiles.refresh().value()
                assertEquals(
                    ALEX.own.weightKg,
                    alex.profiles.profile
                        .first()
                        .value
                        ?.own
                        ?.weightKg,
                )
            }
        }

    @Test
    fun `a profile cached before riding hours existed reads as riding from 9 to 21`() =
        runTest {
            world {
                val alex = device()
                alex.profiles.save(ALEX.copy(own = ALEX.own.copy(ridingHours = RidingHours(fromHour = 7, toHour = 22)))).value()
                alex.settingsFile.edit { stored ->
                    stored[PROFILE] = stored[PROFILE]!!.replace(Regex(",?\"riding(From|To)Hour\":\\d+"), "")
                }

                val profile = alex.profiles.profile.first()

                assertNotNull(profile.updatedAt)
                assertEquals(RidingHours.DEFAULT, profile.value?.rider?.ridingHours)
            }
        }

    @Test
    fun `a profile cached with a name, as earlier versions kept it, reads as the rest of it`() =
        runTest {
            world {
                val alex = device()
                alex.profiles.save(ALEX).value()
                alex.settingsFile.edit { stored ->
                    stored[PROFILE] = stored[PROFILE]!!.replaceFirst("{", "{\"displayName\":\"Alex\",")
                }

                val profile = alex.profiles.profile.first()

                assertNotNull(profile.updatedAt)
                assertEquals(ALEX, profile.value)
            }
        }

    @Test
    fun `cached riding hours this version cannot use read as 9 to 21`() =
        runTest {
            world {
                val alex = device()
                alex.profiles.save(ALEX).value()
                alex.settingsFile.edit { stored ->
                    // Past midnight, which a later version might allow.
                    stored[PROFILE] =
                        stored[PROFILE]!!
                            .replace(
                                "\"ridingFromHour\":9",
                                "\"ridingFromHour\":22",
                            ).replace("\"ridingToHour\":21", "\"ridingToHour\":6")
                }

                val profile = alex.profiles.profile.first()

                assertNotNull(profile.updatedAt)
                assertEquals(RidingHours.DEFAULT, profile.value?.rider?.ridingHours)
                assertEquals(ALEX.own.weightKg, profile.value?.own?.weightKg)
            }
        }

    private companion object {
        /** Where the settings file keeps the profile, the API's JSON. */
        val PROFILE = stringPreferencesKey("profile")
    }
}
