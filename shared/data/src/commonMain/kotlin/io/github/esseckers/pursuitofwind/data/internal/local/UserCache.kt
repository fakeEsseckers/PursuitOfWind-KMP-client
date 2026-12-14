package io.github.esseckers.pursuitofwind.data.internal.local

import androidx.room3.withWriteTransaction
import io.github.esseckers.pursuitofwind.data.model.Cached
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlin.time.Instant

/**
 * Keeps the cache tied to one user. The spot catalog and forecasts are the same for everyone and stay; followed spots,
 * crews, rides, feed positions and the profile belong to the user who fetched them (`CacheOwnershipTest` checks that
 * every table is one or the other, and what goes). They are dropped when another user signs in, and when the server
 * created the user just now ([newUser], `201`): then whatever the cache holds was fetched from a server that has
 * forgotten it (the fake backend after a restart hands out the same ids again).
 */
internal class UserCache(
    private val database: PursuitOfWindDatabase,
    private val settings: LocalSettings,
) {
    suspend fun claimFor(
        userId: String,
        newUser: Boolean,
    ) {
        if (!newUser && settings.cacheOwner() == userId) return
        dropUserData()
        settings.switchOwner(userId)
    }

    /**
     * The account was deleted: the user's settings go first (the alerts, which could still tell the rider about windows
     * of spots they followed, then the profile and the owner), then everything the user's tables hold. A step this
     * device's storage fails at is logged and the next one still runs: the account is gone either way. What such a
     * failure leaves belongs to a user who no longer exists; the next sign-in is a new user (`201`), and [claimFor]
     * with `newUser = true` drops it.
     */
    suspend fun forget() {
        cacheAnswer { settings.forgetUser() }
        cacheAnswer { dropUserData() }
    }

    private suspend fun dropUserData() {
        database.withWriteTransaction {
            database.spots().deleteMySpots()
            database.crews().deleteCrews()
            database.crews().deleteAllMembers()
            database.rides().deleteAll()
            database.syncState().deleteUserState()
        }
    }
}

/** [values] with the time [key] was last fetched. */
internal fun <T> SyncStateDao.cached(
    key: String,
    values: Flow<T>,
): Flow<Cached<T>> = combine(values, observe(key)) { value, state -> Cached(value, state?.updatedAt?.let(Instant::fromEpochMilliseconds)) }

internal suspend fun SyncStateDao.markUpdated(
    key: String,
    at: Instant,
) {
    upsert(SyncStateEntity(key, at.toEpochMilliseconds(), get(key)?.cursor))
}
