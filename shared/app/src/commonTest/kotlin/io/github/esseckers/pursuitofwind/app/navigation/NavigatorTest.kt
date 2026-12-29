package io.github.esseckers.pursuitofwind.app.navigation

import androidx.navigation3.runtime.NavKey
import io.github.esseckers.pursuitofwind.core.link.AppLink
import io.github.esseckers.pursuitofwind.data.model.Cached
import io.github.esseckers.pursuitofwind.data.model.Profile
import io.github.esseckers.pursuitofwind.data.model.WindUnit
import io.github.esseckers.pursuitofwind.engine.model.RiderProfile
import io.github.esseckers.pursuitofwind.engine.model.SkillLevel
import io.github.esseckers.pursuitofwind.feature.spotdetail.nordstrand
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant

class NavigatorTest {
    private val saturday = Destination.SpotDetail("nordstrand-bay", LocalDate(2026, 10, 24))

    @Test
    fun `opening a screen puts it on top and back returns`() {
        val stack = mutableListOf<NavKey>(Destination.Today)
        val navigator = Navigator(stack)

        navigator.open(saturday)
        assertEquals(listOf<NavKey>(Destination.Today, saturday), stack)
        navigator.back()
        assertEquals(listOf<NavKey>(Destination.Today), stack)
    }

    @Test
    fun `a double tap opens one screen and the first screen is never left`() {
        val stack = mutableListOf<NavKey>(Destination.Today)
        val navigator = Navigator(stack)

        navigator.open(saturday)
        navigator.open(saturday)
        navigator.back()
        navigator.back()
        assertEquals(listOf<NavKey>(Destination.Today), stack)
    }

    @Test
    fun `a spot opened from the Spots list takes the place of the one opened from it before`() {
        val nordstrand = Destination.SpotDetail("nordstrand-bay", besideList = true)
        val lakeWeiss = Destination.SpotDetail("lake-weiss", besideList = true)
        val stack = mutableListOf<NavKey>(Destination.Today, Destination.Spots)
        val navigator = Navigator(stack)

        navigator.openBesideList(nordstrand)
        navigator.openBesideList(nordstrand)
        assertEquals(listOf<NavKey>(Destination.Today, Destination.Spots, nordstrand), stack)
        navigator.openBesideList(lakeWeiss)
        assertEquals(listOf<NavKey>(Destination.Today, Destination.Spots, lakeWeiss), stack)
        navigator.back()
        assertEquals(listOf<NavKey>(Destination.Today, Destination.Spots), stack)
    }

    @Test
    fun `a second tap on a screen's back button while it leaves keeps the screen below`() {
        val stack = mutableListOf<NavKey>(Destination.Today, Destination.Spots, saturday)
        val navigator = Navigator(stack)

        navigator.back(from = saturday)
        navigator.back(from = saturday)
        assertEquals(listOf<NavKey>(Destination.Today, Destination.Spots), stack)
    }

    @Test
    fun `the Profile tab sits on top of Today so back returns to Today`() {
        val stack = mutableListOf<NavKey>(Destination.Today)
        val navigator = Navigator(stack)

        navigator.selectTab(AppTab.PROFILE)
        navigator.selectTab(AppTab.PROFILE)
        assertEquals(listOf<NavKey>(Destination.Today, Destination.Profile), stack)
        navigator.back()
        assertEquals(listOf<NavKey>(Destination.Today), stack)
    }

    @Test
    fun `choosing a tab closes the screens opened on top of the other one`() {
        val stack = mutableListOf<NavKey>(Destination.Today, saturday)
        val navigator = Navigator(stack)

        navigator.selectTab(AppTab.PROFILE)
        assertEquals(listOf<NavKey>(Destination.Today, Destination.Profile), stack)
        navigator.selectTab(AppTab.TODAY)
        assertEquals(listOf<NavKey>(Destination.Today), stack)
    }

    @Test
    fun `finishing onboarding leaves Today as the only screen`() {
        val stack = mutableListOf<NavKey>(Destination.Welcome)
        val navigator = Navigator(stack)

        navigator.open(Destination.SetUpProfile)
        navigator.open(Destination.SpotMap())
        navigator.finishSetup()
        assertEquals(listOf<NavKey>(Destination.Today), stack)
        navigator.back()
        assertEquals(listOf<NavKey>(Destination.Today), stack)
    }

    @Test
    fun `an added spot leads to Today with its answer wherever it was added from`() {
        val fromToday = mutableListOf<NavKey>(Destination.Today, Destination.SpotMap())
        val fromSpots = mutableListOf<NavKey>(Destination.Today, Destination.Spots, Destination.SpotMap())

        listOf(fromToday, fromSpots).forEach { stack ->
            Navigator(stack).finishMap(Destination.SpotMap(), added = true)
            assertEquals(listOf<NavKey>(Destination.Today), stack)
        }
    }

    @Test
    fun `the map returns to where it was opened when no spot was added`() {
        val change = Destination.SpotMap(editing = "spt_0001")
        val fromToday = mutableListOf<NavKey>(Destination.Today, Destination.SpotMap())
        val fromSpots = mutableListOf<NavKey>(Destination.Today, Destination.Spots, change)
        val fromForecast = mutableListOf<NavKey>(Destination.Today, saturday, Destination.SpotMap(showing = "nordstrand-bay"))

        Navigator(fromToday).finishMap(Destination.SpotMap(), added = false)
        Navigator(fromSpots).finishMap(change, added = false)
        Navigator(fromForecast).finishMap(Destination.SpotMap(showing = "nordstrand-bay"), added = false)

        assertEquals(listOf<NavKey>(Destination.Today), fromToday)
        assertEquals(listOf<NavKey>(Destination.Today, Destination.Spots), fromSpots)
        assertEquals(listOf<NavKey>(Destination.Today, saturday), fromForecast)
    }

    @Test
    fun `the map at the end of onboarding goes on to Today`() {
        val throughOnboarding = mutableListOf<NavKey>(Destination.Welcome, Destination.SetUpProfile, Destination.SpotMap())
        // A rider who left the app at that step starts there.
        val startedThere = mutableListOf<NavKey>(Destination.SpotMap())

        listOf(throughOnboarding, startedThere).forEach { stack ->
            val navigator = Navigator(stack)
            assertTrue(navigator.mapEndsSetup)
            navigator.finishMap(Destination.SpotMap(), added = false)
            assertEquals(listOf<NavKey>(Destination.Today), stack)
        }
        assertFalse(Navigator(mutableListOf(Destination.Today, Destination.SpotMap())).mapEndsSetup)
        assertFalse(Navigator(mutableListOf(Destination.Today, Destination.Spots, Destination.SpotMap())).mapEndsSetup)
    }

    @Test
    fun `finishing the map twice leaves the screen below open`() {
        val stack = mutableListOf<NavKey>(Destination.Today, Destination.Spots)

        Navigator(stack).apply {
            open(Destination.SpotMap())
            finishMap(Destination.SpotMap(), added = false)
            finishMap(Destination.SpotMap(), added = false)
        }

        assertEquals(listOf<NavKey>(Destination.Today, Destination.Spots), stack)
    }

    @Test
    fun `the Spots tab sits on top of Today like every tab`() {
        val stack = mutableListOf<NavKey>(Destination.Today, Destination.Profile)

        Navigator(stack).selectTab(AppTab.SPOTS)

        assertEquals(listOf<NavKey>(Destination.Today, Destination.Spots), stack)
        assertEquals(listOf(Destination.Today, Destination.Spots, Destination.Profile), AppTab.entries.map { it.destination })
    }

    @Test
    fun `a link to a spot opens its forecast on top of Today whatever was open`() {
        val stack = mutableListOf<NavKey>(Destination.Today, Destination.Profile)
        val navigator = Navigator(stack)

        navigator.open(AppLink.Spot("nordstrand-bay", LocalDate(2026, 10, 24)))
        assertEquals(listOf<NavKey>(Destination.Today, saturday), stack)
        // The same link again opens nothing more.
        navigator.open(AppLink.Spot("nordstrand-bay", LocalDate(2026, 10, 24)))
        assertEquals(listOf<NavKey>(Destination.Today, saturday), stack)
        navigator.back()
        assertEquals(listOf<NavKey>(Destination.Today), stack)
    }

    @Test
    fun `a rider without a profile starts at Welcome and one without a spot at the map and everyone else at Today`() {
        val profile = Profile(RiderProfile(80.0, SkillLevel.INTERMEDIATE, listOf(9.0)), WindUnit.KNOTS)
        val fetched = Instant.parse("2026-10-24T06:00:00Z")

        assertEquals(Destination.Welcome, startDestination(null, Cached(emptyList(), fetched)))
        assertEquals(Destination.SpotMap(), startDestination(profile, Cached(emptyList(), fetched)))
        assertEquals(Destination.Today, startDestination(profile, Cached(listOf(nordstrand()), fetched)))
        // Never fetched, as after an update that emptied the cache: Today finds out whether there are spots.
        assertEquals(Destination.Today, startDestination(profile, Cached(emptyList(), updatedAt = null)))
    }

    @Test
    fun `starting over leaves Welcome as the only screen wherever the rider was`() {
        listOf(
            listOf(Destination.Today, Destination.Profile),
            listOf(Destination.Today, Destination.Spots, saturday),
            listOf(Destination.Welcome, Destination.SetUpProfile, Destination.SpotMap()),
            listOf(Destination.Welcome),
        ).forEach { before ->
            val stack = mutableListOf<NavKey>().apply { addAll(before) }
            val navigator = Navigator(stack)

            navigator.startOver()
            assertEquals(listOf<NavKey>(Destination.Welcome), stack)
            // Back from there leaves the app: nothing is below.
            navigator.back()
            assertEquals(listOf<NavKey>(Destination.Welcome), stack)
        }
    }

    @Test
    fun `starting over never empties the back stack on the way`() {
        val sizes = mutableListOf<Int>()
        val items = mutableListOf<NavKey>(Destination.Today, Destination.Profile)
        val stack =
            object : AbstractMutableList<NavKey>() {
                override val size: Int get() = items.size

                override fun get(index: Int): NavKey = items[index]

                override fun add(
                    index: Int,
                    element: NavKey,
                ) = items.add(index, element)

                override fun removeAt(index: Int): NavKey {
                    sizes += items.size
                    return items.removeAt(index)
                }

                override fun set(
                    index: Int,
                    element: NavKey,
                ): NavKey = items.set(index, element)
            }

        Navigator(stack).startOver()

        assertEquals(listOf<NavKey>(Destination.Welcome), items)
        assertTrue(sizes.isNotEmpty() && sizes.all { it > 1 }, "Entries went while $sizes were there")
    }
}
