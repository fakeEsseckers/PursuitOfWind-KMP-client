package io.github.esseckers.pursuitofwind.data.repository

import io.github.esseckers.pursuitofwind.data.internal.local.LocalSettings
import io.github.esseckers.pursuitofwind.data.internal.local.cacheAnswer
import io.github.esseckers.pursuitofwind.data.internal.mapping.toDto
import io.github.esseckers.pursuitofwind.data.internal.mapping.toProfile
import io.github.esseckers.pursuitofwind.data.internal.network.PursuitOfWindApi
import io.github.esseckers.pursuitofwind.data.internal.network.outcome
import io.github.esseckers.pursuitofwind.data.internal.newIdempotencyKey
import io.github.esseckers.pursuitofwind.data.model.Cached
import io.github.esseckers.pursuitofwind.data.model.Outcome
import io.github.esseckers.pursuitofwind.data.model.Profile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock

/**
 * The rider's profile, kept in DataStore so it is there offline. [save] sends the rider's own kites ([Profile.own]),
 * whatever the rental choice is. The profile it returns carries the choice as the caller knew it; [profile] corrects
 * it at once.
 */
public class ProfileRepository internal constructor(
    private val api: PursuitOfWindApi,
    private val settings: LocalSettings,
    private val clock: Clock,
) {
    /** One request at a time: the answer to a [refresh] sent before a [save] must not replace what was saved. */
    private val requests = Mutex()

    /**
     * The cached profile. [Cached.value] is null when the rider has no profile yet (a new user goes to onboarding);
     * [Cached.updatedAt] is null when it was never fetched.
     */
    public val profile: Flow<Cached<Profile?>> =
        settings.profileWithRentalKites
            .map { (stored, rental) ->
                Cached(stored?.profile?.toProfile(rental), stored?.updatedAt)
            }.distinctUntilChanged()

    /** Whether the rider rents kites; off until they say so. */
    public val rentalKites: Flow<Boolean> = settings.rentalKites

    /**
     * Sets [rentalKites], a choice of this device that applies at once: while it is on, the
     * [Profile.rider] of every profile this repository hands out has every rental size. Only the device keeps it.
     */
    public suspend fun setRentalKites(enabled: Boolean): Outcome<Unit> = outcome { settings.saveRentalKites(enabled) }

    public suspend fun refresh(): Outcome<Unit> = outcome { requests.withLock { settings.saveProfile(api.profile(), clock.now()) } }

    public suspend fun save(profile: Profile): Outcome<Profile> =
        outcome {
            requests.withLock {
                val saved = api.putProfile(profile.toDto(), newIdempotencyKey())
                cacheAnswer { settings.saveProfile(saved, clock.now()) }
                saved.toProfile(profile.rentalKites)
            }
        }
}
