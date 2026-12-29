package io.github.esseckers.pursuitofwind.data.repository

import app.cash.turbine.test
import io.github.esseckers.pursuitofwind.data.model.Profile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** "I rent kites": a choice of the device that changes what the engine gets and never what the server keeps. */
class RentalKitesRepositoryTest {
    @Test
    fun `rental kites are off until the rider switches them on and are stored`() =
        runTest {
            world {
                val alex = device()

                assertFalse(alex.settings.rentalKites.first())
                alex.profiles.setRentalKites(true).value()

                assertTrue(alex.settings.rentalKites.first())
                assertTrue(alex.profiles.rentalKites.first())
            }
        }

    @Test
    fun `a new owner of the cache keeps the rental choice and deleting the account switches it off`() =
        runTest {
            world {
                val alex = device()
                alex.profiles.setRentalKites(true).value()

                alex.settings.switchOwner("usr_9999")
                assertTrue(alex.settings.rentalKites.first())

                alex.settings.forgetUser()
                assertFalse(alex.settings.rentalKites.first())
            }
        }

    @Test
    fun `with rental kites on the engine gets every rental size and the rider's own kites are kept`() =
        runTest {
            world {
                val alex = device()
                alex.profiles.save(ALEX).value()

                alex.profiles.setRentalKites(true).value()
                val rented =
                    alex.profiles.profile
                        .first()
                        .value

                assertEquals(Profile.RENTAL_KITES_M2, rented?.rider?.quiverM2)
                assertEquals(ALEX.own, rented?.own)
                alex.profiles.setRentalKites(false).value()
                assertEquals(
                    ALEX,
                    alex.profiles.profile
                        .first()
                        .value,
                )
            }
        }

    @Test
    fun `the profile flow emits again the moment the switch moves`() =
        runTest {
            world {
                val alex = device()
                alex.profiles.save(ALEX).value()

                alex.profiles.profile.test {
                    assertEquals(ALEX.own.quiverM2, awaitItem().value?.rider?.quiverM2)
                    alex.profiles.setRentalKites(true).value()
                    assertEquals(Profile.RENTAL_KITES_M2, awaitItem().value?.rider?.quiverM2)
                    alex.profiles.setRentalKites(false).value()
                    assertEquals(ALEX.own.quiverM2, awaitItem().value?.rider?.quiverM2)
                    cancelAndIgnoreRemainingEvents()
                }
            }
        }

    @Test
    fun `after the account is forgotten the profile flow never pairs the old profile with another rental choice`() =
        runTest {
            world {
                val alex = device()
                alex.profiles.save(ALEX).value()
                alex.profiles.setRentalKites(true).value()

                alex.profiles.profile.test {
                    assertEquals(true, awaitItem().value?.rentalKites)
                    alex.settings.forgetUser()
                    // The one file changed in one write: the next thing seen is no profile at all.
                    assertEquals(null, awaitItem().value)
                    cancelAndIgnoreRemainingEvents()
                }
            }
        }

    @Test
    fun `a save while rental kites are on sends the rider's own kites and tells the truth about the switch`() =
        runTest {
            world {
                val alex = device()
                alex.profiles.save(ALEX).value()
                alex.profiles.setRentalKites(true).value()
                val shown =
                    alex.profiles.profile
                        .first()
                        .value!!

                // The fake backend rejects more than ten kites: the twelve rental sizes would fail here.
                val saved = alex.profiles.save(shown.copy(own = shown.own.copy(weightKg = 78.0))).value()
                alex.profiles.refresh().value()

                assertTrue(saved.rentalKites)
                assertEquals(ALEX.own.quiverM2, saved.own.quiverM2)
                assertEquals(Profile.RENTAL_KITES_M2, saved.rider.quiverM2)
                val stored =
                    alex.profiles.profile
                        .first()
                        .value
                assertEquals(78.0, stored?.own?.weightKg)
                assertEquals(ALEX.own.quiverM2, stored?.own?.quiverM2)
            }
        }
}
