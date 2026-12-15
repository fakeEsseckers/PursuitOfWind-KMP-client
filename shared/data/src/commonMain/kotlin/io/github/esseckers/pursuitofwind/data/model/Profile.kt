package io.github.esseckers.pursuitofwind.data.model

import io.github.esseckers.pursuitofwind.engine.model.RiderProfile

/**
 * The rider's own profile. [rider] is what the decision engine gets, so screens and background checks pass it to the
 * engine as it is; [displayName] and [windUnit] are for people.
 */
public data class Profile(
    val displayName: String,
    /** The rider as saved, with their own kites: what the form shows and the server keeps. */
    val own: RiderProfile,
    val windUnit: WindUnit,
    /** The rider rents kites where they are: a choice of this device, never sent to the server. */
    val rentalKites: Boolean = false,
) {
    /** What the decision engine gets: with rental kites, every rental size counts as available. */
    val rider: RiderProfile get() = if (rentalKites) own.copy(quiverM2 = RENTAL_KITES_M2) else own

    public companion object {
        /** The sizes a rental has, which the form also offers as the common ones. Never sent to the server. */
        public val RENTAL_KITES_M2: List<Double> = listOf(5.0, 6.0, 7.0, 8.0, 9.0, 10.0, 11.0, 12.0, 13.0, 14.0, 15.0, 17.0)
    }
}

/** How the app shows wind speeds. Values are always stored in m/s. */
public enum class WindUnit {
    KNOTS,
    METERS_PER_SECOND,
    KILOMETERS_PER_HOUR,
    BEAUFORT,
}
