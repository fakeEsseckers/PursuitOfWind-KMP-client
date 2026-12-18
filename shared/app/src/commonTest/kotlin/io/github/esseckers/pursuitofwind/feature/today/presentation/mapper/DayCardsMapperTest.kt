package io.github.esseckers.pursuitofwind.feature.today.presentation.mapper

import io.github.esseckers.pursuitofwind.core.domain.entity.RideRoleEntity
import io.github.esseckers.pursuitofwind.core.ui.DayLabel
import io.github.esseckers.pursuitofwind.core.ui.TimeRange
import io.github.esseckers.pursuitofwind.data.model.GeoPoint
import io.github.esseckers.pursuitofwind.data.model.Person
import io.github.esseckers.pursuitofwind.data.model.Profile
import io.github.esseckers.pursuitofwind.data.model.Ride
import io.github.esseckers.pursuitofwind.data.model.RideStatus
import io.github.esseckers.pursuitofwind.data.model.WindUnit
import io.github.esseckers.pursuitofwind.engine.model.Confidence
import io.github.esseckers.pursuitofwind.engine.model.ForecastHour
import io.github.esseckers.pursuitofwind.engine.model.Reason
import io.github.esseckers.pursuitofwind.engine.model.SpotId
import io.github.esseckers.pursuitofwind.feature.today.BERLIN
import io.github.esseckers.pursuitofwind.feature.today.FRIDAY
import io.github.esseckers.pursuitofwind.feature.today.SATURDAY
import io.github.esseckers.pursuitofwind.feature.today.SUNDAY
import io.github.esseckers.pursuitofwind.feature.today.THURSDAY
import io.github.esseckers.pursuitofwind.feature.today.THURSDAY_8AM
import io.github.esseckers.pursuitofwind.feature.today.alex
import io.github.esseckers.pursuitofwind.feature.today.at
import io.github.esseckers.pursuitofwind.feature.today.day
import io.github.esseckers.pursuitofwind.feature.today.domain.entity.CrewRidesEntity
import io.github.esseckers.pursuitofwind.feature.today.domain.entity.SpotForecastEntity
import io.github.esseckers.pursuitofwind.feature.today.domain.mapper.TodayEvaluationMapper
import io.github.esseckers.pursuitofwind.feature.today.hour
import io.github.esseckers.pursuitofwind.feature.today.mySpot
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.DayUi
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.RideOfferUi
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.RideUi
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.SpotChipUi
import io.github.esseckers.pursuitofwind.feature.today.presentation.model.WindRange
import io.github.esseckers.pursuitofwind.feature.today.ride
import io.github.esseckers.pursuitofwind.feature.today.saturdayOn
import io.github.esseckers.pursuitofwind.feature.today.withPassengers
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class DayCardsMapperTest {
    private val me = Person("usr_0001", "Alex")

    private fun cards(
        forecasts: Map<String, List<ForecastHour>> = mapOf("nordstrand-bay" to saturdayOn()),
        rides: CrewRidesEntity = CrewRidesEntity(emptyList(), hasCrew = false, userId = me.userId),
        rider: Profile = alex(),
        now: Instant = THURSDAY_8AM,
        riderZone: TimeZone = BERLIN,
    ): List<DayUi> {
        val spots =
            forecasts.map { (id, hours) ->
                SpotForecastEntity(mySpot(id, name = NAMES.getValue(id), location = PLACES.getValue(id)), hours)
            }
        val days = TodayEvaluationMapper.evaluate(rider, spots, now, riderZone)
        return DayCardsMapper(profile = rider, spots = spots, crew = rides, now = now, riderZone = riderZone).map(days)
    }

    @Test
    fun `a GO day has the spot and the window in local time with wind and kite and when to leave`() {
        val saturday = assertIs<DayUi.Go>(cards()[2])

        assertEquals(DayLabel.Weekday(DayOfWeek.SATURDAY), saturday.label)
        assertEquals("Nordstrand Bay", saturday.spotName)
        assertEquals(SpotId("nordstrand-bay"), saturday.spotId)
        // Where the route to this spot leads.
        assertEquals(PLACES.getValue("nordstrand-bay"), saturday.location)
        assertEquals(TimeRange("13:00", "17:00"), saturday.window)
        assertEquals(emptyList(), saturday.moreWindows)
        assertEquals(WindRange(18, 22, WindUnit.KNOTS), saturday.wind)
        assertEquals(9.0, saturday.kiteM2)
        assertEquals("10:30", saturday.leaveBy)
        assertEquals(false, saturday.leaveNow)
        assertEquals(Confidence.HIGH, saturday.confidence)
    }

    @Test
    fun `a NO-GO day gives the main reason and the next GO day`() {
        val (today, tomorrow) = cards()

        assertEquals(
            DayUi.NoGo(
                THURSDAY,
                DayLabel.Today,
                Reason.TOO_LIGHT,
                rentalKites = false,
                spots = listOf(SpotChipUi(SpotId("nordstrand-bay"), "Nordstrand Bay")),
                nextGoDay = DayLabel.Weekday(DayOfWeek.SATURDAY),
            ),
            today,
        )
        assertEquals(DayLabel.Tomorrow, tomorrow.label)
    }

    @Test
    fun `a NO-GO day says whether the rider rents kites so that a reason about kites is worded for it`() {
        assertEquals(false, assertIs<DayUi.NoGo>(cards().first()).rentalKites)
        assertEquals(true, assertIs<DayUi.NoGo>(cards(rider = alex().copy(rentalKites = true)).first()).rentalKites)
    }

    @Test
    fun `every spot is listed on a NO-GO day`() {
        val offshore = day(THURSDAY, bearingDeg = 100.0) { 18.0 }
        val today = cards(forecasts = mapOf("nordstrand-bay" to day(THURSDAY) { 6.0 }, "salt-lagoon" to offshore)).first()

        assertEquals(
            listOf(
                SpotChipUi(SpotId("nordstrand-bay"), "Nordstrand Bay"),
                SpotChipUi(SpotId("salt-lagoon"), "Salt Lagoon"),
            ),
            assertIs<DayUi.NoGo>(today).spots,
        )
    }

    @Test
    fun `the route of a GO day leads to the spot of its window and not to another spot of the rider`() {
        val weaker = day(THURSDAY) { 6.0 } + day(FRIDAY) { 6.0 } + day(SATURDAY) { if (it in 14..15) 20.0 else 6.0 }
        // The spot of the day's window is the second of the two here, and the only spot with a window in the test below it.
        val second = assertIs<DayUi.Go>(cards(forecasts = mapOf("salt-lagoon" to weaker, "nordstrand-bay" to saturdayOn()))[2])
        val only = assertIs<DayUi.Go>(cards(forecasts = mapOf("salt-lagoon" to saturdayOn()))[2])

        assertEquals(SpotId("nordstrand-bay"), second.spotId)
        assertEquals(PLACES.getValue("nordstrand-bay"), second.location)
        assertEquals(SpotId("salt-lagoon"), only.spotId)
        assertEquals(PLACES.getValue("salt-lagoon"), only.location)
    }

    @Test
    fun `the next best windows are offered as alternatives`() {
        val weaker = day(THURSDAY) { 6.0 } + day(FRIDAY) { 6.0 } + day(SATURDAY) { if (it in 14..15) 20.0 else 6.0 }
        val saturday = cards(forecasts = mapOf("nordstrand-bay" to saturdayOn(), "salt-lagoon" to weaker))[2]

        assertEquals(
            listOf(SpotChipUi(SpotId("salt-lagoon"), "Salt Lagoon")),
            assertIs<DayUi.Go>(saturday).alternatives,
        )
    }

    @Test
    fun `the other spots are listed once each in the order of their best window and never the day's own spot`() {
        val light = day(THURSDAY) { 6.0 } + day(FRIDAY) { 6.0 }
        // Nordstrand Bay wins with 13:00–17:00 and has a second window in the morning, 09:00–11:00.
        val own = light + day(SATURDAY) { if (it in 9..10 || it in 13..16) 20.0 else 6.0 }
        // Salt Lagoon has the next longest window, 09:00–12:00, and a second one; Lake Weiss has one short window.
        val twice = light + day(SATURDAY) { if (it in 9..11 || it in 14..15) 20.0 else 6.0 }
        val once = light + day(SATURDAY) { if (it in 14..15) 20.0 else 6.0 }
        val saturday =
            assertIs<DayUi.Go>(cards(forecasts = mapOf("lake-weiss" to once, "nordstrand-bay" to own, "salt-lagoon" to twice))[2])

        assertEquals(SpotId("nordstrand-bay"), saturday.spotId)
        assertEquals(TimeRange("13:00", "17:00"), saturday.window)
        assertEquals(
            listOf(SpotChipUi(SpotId("salt-lagoon"), "Salt Lagoon"), SpotChipUi(SpotId("lake-weiss"), "Lake Weiss")),
            saturday.alternatives,
        )
        // The day's own second window is a line of its card, and only its own: Salt Lagoon's second one is not.
        assertEquals(listOf(TimeRange("09:00", "11:00")), saturday.moreWindows)
    }

    @Test
    fun `the other windows of the day at its own spot are named by the clock`() {
        val light = day(THURSDAY) { 6.0 } + day(FRIDAY) { 6.0 }
        // Daylight until 20:00 here. The day's window is the longest, 16:00–20:00, and the engine ranks 12:00–15:00
        // before 09:00–11:00, the longer first.
        val windy = day(SATURDAY) { if (it in 9..10 || it in 12..14 || it in 16..19) 20.0 else 6.0 }
        val saturday =
            assertIs<DayUi.Go>(cards(forecasts = mapOf("nordstrand-bay" to light + windy.map { it.copy(isDaylight = true) }))[2])

        assertEquals(TimeRange("16:00", "20:00"), saturday.window)
        assertEquals(listOf(TimeRange("09:00", "11:00"), TimeRange("12:00", "15:00")), saturday.moreWindows)
        assertEquals(emptyList(), saturday.alternatives)
    }

    @Test
    fun `a GO day lists the rides of the crew to that spot on that day with the role of the rider`() {
        val rides =
            listOf(
                ride("andrei", departHour = 10).withPassengers(Person("usr_mira", "Mira")),
                ride("mine", departHour = 9).copy(driver = me),
                ride("full", departHour = 11).copy(seatsTotal = 1).withPassengers(me),
                ride("friday", date = FRIDAY),
                ride("elsewhere").copy(spotId = SpotId("salt-lagoon")),
                ride("cancelled").copy(status = RideStatus.CANCELLED),
            )
        val saturday = assertIs<DayUi.Go>(cards(rides = CrewRidesEntity(rides, hasCrew = true, userId = me.userId))[2])

        assertEquals(
            listOf(
                RideUi("mine", "Alex", "09:00", departed = false, seatsFree = 3, role = RideRoleEntity.DRIVER, pending = false),
                RideUi("andrei", "Andrei", "10:00", departed = false, seatsFree = 2, role = RideRoleEntity.NONE, pending = false),
                RideUi("full", "Andrei", "11:00", departed = false, seatsFree = 0, role = RideRoleEntity.PASSENGER, pending = false),
            ),
            saturday.rides,
        )
        assertTrue(saturday.hasCrew)
    }

    @Test
    fun `with a crew a GO day offers a ride for its riding time unless the rider already drives or rides`() {
        fun offer(vararg rides: Ride) =
            assertIs<DayUi.Go>(cards(rides = CrewRidesEntity(rides.toList(), hasCrew = true, userId = me.userId))[2]).offer
        val andrei = ride("andrei", departHour = 10)

        assertEquals(RideOfferUi(SpotId("nordstrand-bay"), at(SATURDAY, 13), at(SATURDAY, 17), at(SATURDAY, 10, 30)), offer())
        assertEquals(offer(), offer(andrei))
        assertEquals(null, offer(ride("mine").copy(driver = me)))
        assertEquals(null, offer(andrei.withPassengers(me)))
        assertEquals(null, assertIs<DayUi.Go>(cards()[2]).offer)
    }

    @Test
    fun `an offered ride carries the time to leave even once it has passed for the form to decide`() {
        val windyToday = day(THURSDAY) { hour -> if (hour < 10) 12.0 else 18.0 }
        val crew = CrewRidesEntity(emptyList(), hasCrew = true, userId = me.userId)
        val today = assertIs<DayUi.Go>(cards(forecasts = mapOf("nordstrand-bay" to windyToday), rides = crew).single())

        assertEquals(RideOfferUi(SpotId("nordstrand-bay"), at(THURSDAY, 10, 30), at(THURSDAY, 17), at(THURSDAY, 6, 30)), today.offer)
    }

    @Test
    fun `wind is shown in the unit of the rider`() {
        fun saturdayWind(unit: WindUnit) = assertIs<DayUi.Go>(cards(rider = alex(unit))[2]).wind

        assertEquals(WindRange(9, 11, WindUnit.METERS_PER_SECOND), saturdayWind(WindUnit.METERS_PER_SECOND))
        assertEquals(WindRange(33, 41, WindUnit.KILOMETERS_PER_HOUR), saturdayWind(WindUnit.KILOMETERS_PER_HOUR))
        assertEquals(WindRange(5, 6, WindUnit.BEAUFORT), saturdayWind(WindUnit.BEAUFORT))
    }

    @Test
    fun `once the time to leave has passed the card says to leave now and shows only the time left to ride`() {
        // The window opens at 09:00, when the riding hours start, so the time to leave was 06:30 (2 h drive, 30 min to
        // rig). Leaving now, at 08:00, means riding from 10:30. The morning is lighter.
        val windyToday = day(THURSDAY) { hour -> if (hour < 10) 12.0 else 18.0 }
        val today = assertIs<DayUi.Go>(cards(forecasts = mapOf("nordstrand-bay" to windyToday)).single())

        assertTrue(today.leaveNow)
        assertEquals("06:30", today.leaveBy)
        assertEquals(TimeRange("10:30", "17:00"), today.window)
        assertEquals(WindRange(18, 18, WindUnit.KNOTS), today.wind)
    }

    @Test
    fun `rides that already left are marked as departed`() {
        val rides = listOf(ride("early", departHour = 9), ride("later", departHour = 12))
        val saturday = cards(rides = CrewRidesEntity(rides, hasCrew = true, userId = me.userId), now = at(SATURDAY, 10)).first()

        assertEquals(listOf(true, false), assertIs<DayUi.Go>(saturday).rides.map { it.departed })
    }

    @Test
    fun `a spot behind the time zone of the rider does not bring back yesterday`() {
        // 00:30 on Friday in Berlin, where the rider is, is still Thursday 23:30 in London, where the spot is.
        val londonSpot = SpotForecastEntity(mySpot("nordstrand-bay", zone = TimeZone.of("Europe/London")), saturdayOn())
        val noRides = CrewRidesEntity(emptyList(), hasCrew = false, userId = null)
        val days = TodayEvaluationMapper.evaluate(alex(), listOf(londonSpot), now = at(FRIDAY, 0, 30), riderZone = BERLIN)
        val cards = DayCardsMapper(alex(), listOf(londonSpot), noRides, now = at(FRIDAY, 0, 30), riderZone = BERLIN).map(days)

        assertEquals(listOf(DayLabel.Today, DayLabel.Tomorrow), cards.map { it.label })
        assertTrue(cards.none { it.date < FRIDAY })
    }

    @Test
    fun `day labels and departure times follow the time zone of the rider`() {
        // 23:30 in London is already Friday 00:30 in Berlin, where the spot is.
        val cards = cards(now = at(FRIDAY, 0, 30), riderZone = TimeZone.of("Europe/London"))

        assertEquals(listOf(FRIDAY, SATURDAY), cards.map { it.date })
        assertEquals(listOf(DayLabel.Tomorrow, DayLabel.Weekday(DayOfWeek.SATURDAY)), cards.map { it.label })
        assertEquals("09:30", assertIs<DayUi.Go>(cards[1]).leaveBy)
        assertEquals(TimeRange("13:00", "17:00"), assertIs<DayUi.Go>(cards[1]).window)
    }

    @Test
    fun `only today and the next two days are shown`() {
        val fourDays = saturdayOn() + day(SUNDAY) { 18.0 }

        assertEquals(listOf(THURSDAY, FRIDAY, SATURDAY), cards(forecasts = mapOf("nordstrand-bay" to fourDays)).map { it.date })
    }

    @Test
    fun `days before today in the time zone of the spot are left out`() {
        val late = cards(now = THURSDAY_8AM + 17.hours)

        assertEquals(listOf(FRIDAY, SATURDAY), late.map { it.date })
        assertEquals(listOf(DayLabel.Today, DayLabel.Tomorrow), late.map { it.label })
    }

    private companion object {
        val NAMES = mapOf("nordstrand-bay" to "Nordstrand Bay", "salt-lagoon" to "Salt Lagoon", "lake-weiss" to "Lake Weiss")

        /** Each spot at a place of its own, so a card with another spot's place is seen. */
        val PLACES =
            mapOf(
                "nordstrand-bay" to GeoPoint(54.5, 8.8),
                "salt-lagoon" to GeoPoint(54.45, 8.95),
                "lake-weiss" to GeoPoint(54.3, 9.1),
            )
    }
}
