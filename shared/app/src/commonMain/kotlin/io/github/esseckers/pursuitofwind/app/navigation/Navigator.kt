package io.github.esseckers.pursuitofwind.app.navigation

import androidx.navigation3.runtime.NavKey
import io.github.esseckers.pursuitofwind.core.AppFeatures
import io.github.esseckers.pursuitofwind.core.link.AppLink
import io.github.esseckers.pursuitofwind.data.model.Profile

/**
 * Moves through the [backStack]. Screens never touch it: each one gets lambdas such as `onOpenSpot` and `onBack`, which
 * call this. A destination that is already on top is not opened twice, so a double tap opens one screen.
 *
 * There is one back stack. Today is its root once the rider is set up, and every other tab sits on top of Today, so
 * back from a tab returns to Today and back from Today leaves the app. [features] says which tabs and links exist.
 */
internal class Navigator(
    private val backStack: MutableList<NavKey>,
    private val features: AppFeatures = AppFeatures(),
) {
    /**
     * Whether the spot picker is the last step of onboarding, which the rider goes on from, and not a visit from a tab:
     * nothing is under it, or what onboarding puts there.
     */
    val pickingEndsSetup: Boolean
        get() {
            val below = backStack.getOrNull(backStack.lastIndexOf(Destination.PickSpots) - 1)
            return below == null || below == Destination.Welcome || below == Destination.SetUpProfile
        }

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
     * animates out would otherwise close the screen below as well.
     */
    fun back(from: NavKey) {
        if (backStack.lastOrNull() == from) back()
    }

    /**
     * Shows the tab [tab]: Today alone, or [tab] on top of Today. Screens opened on top of the old tab close. A tab that
     * is switched off is not shown.
     */
    fun selectTab(tab: AppTab) {
        if (tab !in features.tabs()) return
        show(if (tab == AppTab.TODAY) listOf(Destination.Today) else listOf(Destination.Today, tab.destination))
    }

    /**
     * Opens what [link] asks for, for a rider who is set up: the Crew tab for an invitation, where the join dialog
     * takes its code, or a spot's forecast on top of Today. Whatever was open on top of Today closes, as with a tab.
     * While the crew is switched off an invitation opens nothing.
     *
     * Returns true when nothing more waits for [link] and it can be marked as opened: a spot, or an invitation that is
     * dropped. An invitation that opened the Crew tab stays until the tab takes its code.
     */
    fun open(link: AppLink): Boolean =
        when (link) {
            is AppLink.Invite -> {
                if (features.crew) selectTab(AppTab.CREW)
                !features.crew
            }

            is AppLink.Spot -> {
                show(listOf(Destination.Today, Destination.SpotDetail(link.spotId, link.date)))
                true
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
     * Leaves the spot picker: back to where it was opened, or on to Today at the end of onboarding. Does nothing once the
     * picker is gone, so a second "Done" during the exit animation cannot also close the screen below.
     */
    fun finishPicking() {
        if (backStack.lastOrNull() != Destination.PickSpots) return
        if (pickingEndsSetup) finishSetup() else back()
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
 * Where the app starts on a fresh launch: Welcome for a rider without a profile; the spot picker, as the last step of
 * onboarding, for a rider with a profile who follows no spot yet (there is no way on without a spot); Today for everyone
 * else. [followsSpots] is whether the cached list of followed spots is not empty.
 */
internal fun startDestination(
    profile: Profile?,
    followsSpots: Boolean,
): Destination =
    when {
        profile == null -> Destination.Welcome
        !followsSpots -> Destination.PickSpots
        else -> Destination.Today
    }
