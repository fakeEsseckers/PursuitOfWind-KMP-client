package io.github.esseckers.pursuitofwind.app.navigation

import androidx.navigation3.runtime.NavKey
import io.github.esseckers.pursuitofwind.core.AppFeatures
import io.github.esseckers.pursuitofwind.core.link.AppLink
import io.github.esseckers.pursuitofwind.data.model.Profile
import io.github.esseckers.pursuitofwind.data.model.WindUnit
import io.github.esseckers.pursuitofwind.engine.model.RiderProfile
import io.github.esseckers.pursuitofwind.engine.model.SkillLevel
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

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
        navigator.open(Destination.PickSpots)
        navigator.finishSetup()
        assertEquals(listOf<NavKey>(Destination.Today), stack)
        navigator.back()
        assertEquals(listOf<NavKey>(Destination.Today), stack)
    }

    @Test
    fun `the spot picker returns to where it was opened when done`() {
        val fromToday = mutableListOf<NavKey>(Destination.Today)
        val fromSpots = mutableListOf<NavKey>(Destination.Today, Destination.Spots)

        Navigator(fromToday).apply {
            open(Destination.PickSpots)
            finishPicking()
        }
        Navigator(fromSpots).apply {
            open(Destination.PickSpots)
            finishPicking()
        }

        assertEquals(listOf<NavKey>(Destination.Today), fromToday)
        assertEquals(listOf<NavKey>(Destination.Today, Destination.Spots), fromSpots)
    }

    @Test
    fun `the spot picker at the end of onboarding goes on to Today`() {
        val stack = mutableListOf<NavKey>(Destination.Welcome, Destination.SetUpProfile, Destination.PickSpots)

        Navigator(stack).finishPicking()

        assertEquals(listOf<NavKey>(Destination.Today), stack)
    }

    @Test
    fun `a second Done after the picker closed leaves the screen below open`() {
        val stack = mutableListOf<NavKey>(Destination.Today, Destination.Spots)

        Navigator(stack).apply {
            open(Destination.PickSpots)
            finishPicking()
            finishPicking()
        }

        assertEquals(listOf<NavKey>(Destination.Today, Destination.Spots), stack)
    }

    @Test
    fun `the Spots and Crew tabs sit on top of Today like every tab`() {
        val stack = mutableListOf<NavKey>(Destination.Today, Destination.Profile)
        val navigator = Navigator(stack, AppFeatures(crew = true))

        navigator.selectTab(AppTab.SPOTS)
        val spots = stack.toList()
        navigator.selectTab(AppTab.CREW)

        assertEquals(listOf<NavKey>(Destination.Today, Destination.Spots), spots)
        assertEquals(listOf<NavKey>(Destination.Today, Destination.Crew), stack)
        assertEquals(
            listOf(Destination.Today, Destination.Spots, Destination.Crew, Destination.Profile),
            AppTab.entries.map { it.destination },
        )
    }

    @Test
    fun `a link to a spot opens its forecast on top of Today whatever was open`() {
        val stack = mutableListOf<NavKey>(Destination.Today, Destination.Profile)
        val navigator = Navigator(stack)

        assertTrue(navigator.open(AppLink.Spot("nordstrand-bay", LocalDate(2026, 10, 24))))
        assertEquals(listOf<NavKey>(Destination.Today, saturday), stack)
        // The same link again opens nothing more.
        navigator.open(AppLink.Spot("nordstrand-bay", LocalDate(2026, 10, 24)))
        assertEquals(listOf<NavKey>(Destination.Today, saturday), stack)
        navigator.back()
        assertEquals(listOf<NavKey>(Destination.Today), stack)
    }

    @Test
    fun `an invitation link opens the Crew tab over Today`() {
        val stack = mutableListOf<NavKey>(Destination.Today, saturday)
        val navigator = Navigator(stack, AppFeatures(crew = true))

        val done = navigator.open(AppLink.Invite("WIND-4KQ7"))

        assertEquals(listOf<NavKey>(Destination.Today, Destination.Crew), stack)
        // The Crew tab still has to take the code, so the link keeps waiting.
        assertFalse(done)
    }

    @Test
    fun `without the crew an invitation link opens nothing and is done with`() {
        val stack = mutableListOf<NavKey>(Destination.Today, saturday)
        val navigator = Navigator(stack, AppFeatures(crew = false))

        val done = navigator.open(AppLink.Invite("WIND-4KQ7"))

        assertEquals(listOf<NavKey>(Destination.Today, saturday), stack)
        assertTrue(done)
    }

    @Test
    fun `without the crew the Crew tab is neither listed nor selectable`() {
        val stack = mutableListOf<NavKey>(Destination.Today, Destination.Spots)
        val navigator = Navigator(stack, AppFeatures(crew = false))

        navigator.selectTab(AppTab.CREW)

        assertEquals(listOf<NavKey>(Destination.Today, Destination.Spots), stack)
        assertEquals(listOf(AppTab.TODAY, AppTab.SPOTS, AppTab.PROFILE), AppFeatures(crew = false).tabs())
        assertEquals(AppTab.entries, AppFeatures(crew = true).tabs())
    }

    @Test
    fun `a rider without a profile starts at Welcome and one without a spot at the spot picker and everyone else at Today`() {
        val profile = Profile("Alex", RiderProfile(80.0, SkillLevel.INTERMEDIATE, listOf(9.0)), WindUnit.KNOTS)

        assertEquals(Destination.Welcome, startDestination(null, followsSpots = false))
        assertEquals(Destination.PickSpots, startDestination(profile, followsSpots = false))
        assertEquals(Destination.Today, startDestination(profile, followsSpots = true))
    }

    @Test
    fun `starting over leaves Welcome as the only screen wherever the rider was`() {
        listOf(
            listOf(Destination.Today, Destination.Profile),
            listOf(Destination.Today, Destination.Spots, saturday),
            listOf(Destination.Welcome, Destination.SetUpProfile, Destination.PickSpots),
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
