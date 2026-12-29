package io.github.esseckers.pursuitofwind.app.navigation

import androidx.navigation3.runtime.NavKey
import io.github.esseckers.pursuitofwind.core.link.AppLink
import io.github.esseckers.pursuitofwind.data.model.Cached
import io.github.esseckers.pursuitofwind.data.model.Profile
import io.github.esseckers.pursuitofwind.data.model.Spot

/**
 * Moves through the [backStack]. Screens never touch it: each one gets lambdas such as `onOpenSpot` and `onBack`, which
 * call this. A destination that is already on top is not opened twice, so a double tap opens one screen.
 *
 * There is one back stack. Today is its root once the rider is set up, and every other tab sits on top of Today, so
 * back from a tab returns to Today and back from Today leaves the app.
 */
internal class Navigator(
    private val backStack: MutableList<NavKey>,
) {
    /**
     * Whether the map to add a spot is the last step of onboarding, which the rider goes on from, and not a visit from a
     * tab: nothing is under it, or what onboarding puts there.
     */
    val mapEndsSetup: Boolean
        get() {
            val below = backStack.getOrNull(backStack.indexOfLast { it is Destination.SpotMap } - 1)
            return below == null || below == Destination.Welcome || below == Destination.SetUpProfile
        }

    /** Whether the rider is on their way from Welcome through onboarding: there is no profile yet that could be missed. */
    val settingUp: Boolean
        get() = backStack.firstOrNull() == Destination.Welcome

    fun open(destination: Destination) {
        if (backStack.lastOrNull() != destination) backStack.add(destination)
    }

    /**
     * Opens [detail] from the Spots list. On a wide window the list stays on screen beside the detail, so a detail that
     * was opened from it before is replaced, not stacked: back from any of them returns to the list. On a phone the list
     * is on top when it is tapped, so the detail opens over it.
     */
    fun openBesideList(detail: Destination.SpotDetail) {
        val top = backStack.lastOrNull()
        when {
            top == detail -> Unit
            top is Destination.SpotDetail && top.besideList -> backStack[backStack.lastIndex] = detail
            else -> backStack.add(detail)
        }
    }

    /** Leaves the top screen; the first screen stays, and the system closes the app from there. */
    fun back() {
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }

    /**
     * Leaves [from] if it is still the top screen. A screen's own back button calls this: a second tap while the screen
     * animates out would otherwise close the screen below as well. So does the Spots list for the forecast beside it of a
     * spot the rider removed.
     */
    fun back(from: NavKey) {
        if (backStack.lastOrNull() == from) back()
    }

    /** Shows the tab [tab]: Today alone, or [tab] on top of Today. Screens opened on top of the old tab close. */
    fun selectTab(tab: AppTab) {
        show(if (tab == AppTab.TODAY) listOf(Destination.Today) else listOf(Destination.Today, tab.destination))
    }

    /**
     * Opens what [link] asks for, for a rider who is set up: a spot's forecast on top of Today. Whatever was open on top
     * of Today closes, as with a tab.
     */
    fun open(link: AppLink) {
        when (link) {
            is AppLink.Spot -> show(listOf(Destination.Today, Destination.SpotDetail(link.spotId, link.date)))
        }
    }

    /** Ends onboarding: Today becomes the only screen. */
    fun finishSetup() {
        show(listOf(Destination.Today))
    }

    /**
     * Back to the first screen, as on a fresh install: Welcome is the only entry. The rider's account is gone, so every
     * other screen leaves with its ViewModel; the stack is never empty in between ([show]).
     */
    fun startOver() {
        show(listOf(Destination.Welcome))
    }

    /**
     * Leaves [map] once its work is done: with a spot [added], on to Today, which has the answer for it; otherwise back to
     * where it was opened, or on to Today at the end of onboarding. Does nothing when the map is no longer on top, so
     * finishing twice cannot also close the screen below.
     */
    fun finishMap(
        map: Destination.SpotMap,
        added: Boolean,
    ) {
        if (backStack.lastOrNull() != map) return
        if (added || mapEndsSetup) finishSetup() else back()
    }

    /**
     * Makes the back stack [target]. Entries that already match keep their state; the stack is never empty in between,
     * because the new entries are added before the old ones go.
     */
    private fun show(target: List<Destination>) {
        val keep = backStack.zip(target).takeWhile { (current, wanted) -> current == wanted }.size
        val added = target.drop(keep)
        backStack.addAll(added)
        repeat(backStack.size - keep - added.size) { backStack.removeAt(keep) }
    }
}

/**
 * Where the app starts on a fresh launch: Welcome for a rider without a profile; the map, to add the first spot as the
 * last step of onboarding, for a rider with a profile and no spot; Today for everyone else. [spots] is the cached list: one
 * that was never fetched says nothing about the rider's spots, so Today fetches it and asks for a spot if there is none.
 */
internal fun startDestination(
    profile: Profile?,
    spots: Cached<List<Spot>>,
): Destination =
    when {
        profile == null -> Destination.Welcome
        spots.value.isEmpty() && spots.updatedAt != null -> Destination.SpotMap()
        else -> Destination.Today
    }
