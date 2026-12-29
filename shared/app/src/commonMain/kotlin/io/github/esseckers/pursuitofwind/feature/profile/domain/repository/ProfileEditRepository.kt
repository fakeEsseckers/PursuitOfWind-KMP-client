package io.github.esseckers.pursuitofwind.feature.profile.domain.repository

import io.github.esseckers.pursuitofwind.data.model.AppLanguage
import io.github.esseckers.pursuitofwind.data.model.Outcome
import io.github.esseckers.pursuitofwind.data.model.Profile
import kotlinx.coroutines.flow.Flow

/**
 * The rider's saved profile and saving a new one, the app's language, and whether the app tells the rider about new
 * session windows. The cache is the source of truth; the form on screen is a draft.
 */
internal interface ProfileEditRepository {
    /**
     * The saved profile, null while the rider has none. Emits again after every save. The form never sees the rental
     * choice: [Profile.rentalKites] is always false here, and the choice is the separate [rentalKites] flow.
     */
    val profile: Flow<Profile?>

    /** The app's language, a choice of this device that applies at once. */
    val language: Flow<AppLanguage>

    /** Whether the rider asked to be told about new session windows; a choice of this device too. */
    val alerts: Flow<Boolean>

    /** Whether the rider rents kites where they are; a choice of this device that applies at once. */
    val rentalKites: Flow<Boolean>

    /** Fetches the profile the server has for this device, if any, into [profile]. Never throws, apart from cancellation. */
    suspend fun refresh(): Outcome<Unit>

    /** Saves [profile] on the server and in the cache. Never throws, apart from cancellation. */
    suspend fun save(profile: Profile): Outcome<Profile>

    suspend fun setLanguage(language: AppLanguage): Outcome<Unit>

    suspend fun setAlerts(on: Boolean): Outcome<Unit>

    /** Stores whether the rider rents kites, on this device only. */
    suspend fun setRentalKites(on: Boolean): Outcome<Unit>

    /**
     * Deletes the rider's account on the server, and on success the device forgets the rider. Fails, with nothing
     * changed on the device, when the server refuses or cannot be reached. Never throws. Once started it runs to its
     * end, also when the screen that asked has gone: an account deleted on the server is not left remembered here.
     */
    suspend fun deleteAccount(): Outcome<Unit>
}
