package io.github.esseckers.pursuitofwind.app.navigation

import androidx.navigation3.runtime.NavKey
import androidx.savedstate.serialization.SavedStateConfiguration
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.modules.SerializersModule
import kotlinx.serialization.modules.polymorphic

/**
 * The app's screens as back stack keys. They are serializable, so the back stack survives process death; the values
 * are plain, so they also fit a deep link later.
 */
@Serializable
internal sealed interface Destination : NavKey {
    /** The first screen of a new rider: what the app does, and the way into setting it up. */
    @Serializable
    data object Welcome : Destination

    /** Onboarding, step one: the rider's profile, with "Continue" to the spots. */
    @Serializable
    data object SetUpProfile : Destination

    /** Choosing favorite spots and drive times: onboarding step two, or opened from Today or the Spots tab. */
    @Serializable
    data object PickSpots : Destination

    /**
     * The map of spots: add a spot by pointing at its beach and water, or follow one; opened from the spot picker. With
     * [editing], it changes that spot, which the rider added; opened so from the Spots tab. With [showing], it opens on
     * that spot, chosen as if its marker had been tapped; opened so from the spot's own screen.
     */
    @Serializable
    data class SpotMap(
        val editing: String? = null,
        val showing: String? = null,
    ) : Destination

    /** Tab: the answer for today and the next days. The root of the app once the rider is set up. */
    @Serializable
    data object Today : Destination

    /** Tab: the spots the rider follows, changed in place. */
    @Serializable
    data object Spots : Destination

    /** Tab: the rider's profile, saved in place. */
    @Serializable
    data object Profile : Destination

    /**
     * The hourly forecast of the spot [spotId], opened at [date] (local to the spot) if given. [besideList] when it was
     * opened from the Spots list: on a wide window it then shows beside the list instead of over it.
     */
    @Serializable
    data class SpotDetail(
        val spotId: String,
        val date: LocalDate? = null,
        val besideList: Boolean = false,
    ) : Destination
}

/** The app's tabs, in the order they show, and the screen each one shows. Every tab's screen carries the tabs. */
internal enum class AppTab(
    val destination: Destination,
) {
    TODAY(Destination.Today),
    SPOTS(Destination.Spots),
    PROFILE(Destination.Profile),
}

/**
 * How the back stack is saved. On iOS there is no reflection, so every [Destination] is registered here by hand; a new
 * screen that is missing fails to save on the first test that navigates to it.
 */
internal val navigationConfiguration: SavedStateConfiguration =
    SavedStateConfiguration {
        serializersModule =
            SerializersModule {
                polymorphic(NavKey::class) {
                    subclass(Destination.Welcome::class, Destination.Welcome.serializer())
                    subclass(Destination.SetUpProfile::class, Destination.SetUpProfile.serializer())
                    subclass(Destination.PickSpots::class, Destination.PickSpots.serializer())
                    subclass(Destination.SpotMap::class, Destination.SpotMap.serializer())
                    subclass(Destination.Today::class, Destination.Today.serializer())
                    subclass(Destination.Spots::class, Destination.Spots.serializer())
                    subclass(Destination.Profile::class, Destination.Profile.serializer())
                    subclass(Destination.SpotDetail::class, Destination.SpotDetail.serializer())
                }
            }
    }
