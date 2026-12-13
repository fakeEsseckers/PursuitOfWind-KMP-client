package io.github.esseckers.pursuitofwind.data.internal.sync

import androidx.room3.withWriteTransaction
import io.github.esseckers.pursuitofwind.contract.ApiLimits
import io.github.esseckers.pursuitofwind.contract.CrewEventDto
import io.github.esseckers.pursuitofwind.contract.CrewFeedDto
import io.github.esseckers.pursuitofwind.contract.MemberJoinedEventDto
import io.github.esseckers.pursuitofwind.contract.MemberLeftEventDto
import io.github.esseckers.pursuitofwind.contract.ProblemCode
import io.github.esseckers.pursuitofwind.contract.RideCancelledEventDto
import io.github.esseckers.pursuitofwind.contract.RideCreatedEventDto
import io.github.esseckers.pursuitofwind.contract.RideDto
import io.github.esseckers.pursuitofwind.contract.SeatReleasedEventDto
import io.github.esseckers.pursuitofwind.contract.SeatTakenEventDto
import io.github.esseckers.pursuitofwind.contract.UnknownCrewEventDto
import io.github.esseckers.pursuitofwind.data.internal.local.PursuitOfWindDatabase
import io.github.esseckers.pursuitofwind.data.internal.local.SyncKeys
import io.github.esseckers.pursuitofwind.data.internal.local.SyncStateEntity
import io.github.esseckers.pursuitofwind.data.internal.local.markUpdated
import io.github.esseckers.pursuitofwind.data.internal.mapping.toEntity
import io.github.esseckers.pursuitofwind.data.internal.network.ApiException
import io.github.esseckers.pursuitofwind.data.internal.network.PursuitOfWindApi
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Clock

/**
 * Keeps a crew's members and rides current from the server, through [store]: reloads them, and applies the crew's
 * event feed.
 *
 * Without a position yet, or when the server answers `410 FEED_RESET`, it starts over: it remembers the newest event
 * first and then reloads members and rides, so no event between the two calls is lost (events are applied by version,
 * so seeing one twice is harmless). Syncs run one at a time, so a sync from the UI and one from a background task
 * cannot interleave. [refreshRides] on its own (a pull to refresh) can run beside a sync: the store only moves rides
 * forward, so the two cannot undo each other's changes. [refreshMembers] takes its turn with the syncs, because a
 * member can leave: a list fetched before the leaving must not be saved after the event that removed the member.
 */
internal class CrewFeedSync(
    private val api: PursuitOfWindApi,
    private val database: PursuitOfWindDatabase,
    private val store: CrewStore,
    private val clock: Clock,
    private val pageSize: Int = PAGE_SIZE,
) {
    private val rides = database.rides()
    private val sync = database.syncState()
    private val syncing = Mutex()

    /** Applies the feed events after the last one applied. */
    suspend fun sync(crewId: String) {
        syncing.withLock {
            val cursor = sync.get(SyncKeys.feed(crewId))?.cursor
            if (cursor == null) resync(crewId) else catchUp(crewId, cursor)
        }
    }

    /** Adds the server's members of [crewId], between two syncs and never beside one. */
    suspend fun refreshMembers(crewId: String) {
        syncing.withLock { store.saveMembers(crewId, api.members(crewId).items, clock.now()) }
    }

    /** Brings the rides of [crewId] to the server's list (see [CrewStore.saveRides]). */
    suspend fun refreshRides(crewId: String) {
        val now = clock.now()
        val cachedBefore = store.rideIds(crewId)
        store.saveRides(crewId, cachedBefore, api.rides(crewId, now).items, now)
    }

    private suspend fun resync(crewId: String) {
        val newest = api.feed(crewId, since = null, limit = 1).lastEventId
        // The list is fetched after the feed position was taken, so the cache holds exactly these members afterwards.
        store.saveMembers(crewId, api.members(crewId).items, clock.now(), replace = true)
        refreshRides(crewId)
        saveCursor(crewId, newest)
    }

    private suspend fun catchUp(
        crewId: String,
        cursor: String,
    ) {
        var since: String? = cursor.ifEmpty { null }
        do {
            val fromEmptyFeed = since == null
            val page = page(crewId, since) ?: return resync(crewId)
            // Without `since` the server sends only the newest events: a full page may hide older ones.
            if (fromEmptyFeed && page.items.size >= pageSize) return resync(crewId)
            val missing = fetchMissingRides(page)
            database.withWriteTransaction {
                missing.forEach { store.putNewer(it.toEntity()) }
                page.items.forEach { store.putEvent(it) }
                since = page.lastEventId ?: since
                saveCursor(crewId, since)
            }
        } while (page.hasMore && page.lastEventId != null)
        database.withWriteTransaction {
            sync.markUpdated(SyncKeys.members(crewId), clock.now())
            sync.markUpdated(SyncKeys.rides(crewId), clock.now())
        }
    }

    /** A page of events after [since]; null when the server reset the feed. */
    private suspend fun page(
        crewId: String,
        since: String?,
    ): CrewFeedDto? =
        try {
            api.feed(crewId, since, pageSize)
        } catch (e: ApiException) {
            if (e.code != ProblemCode.FEED_RESET) throw e
            null
        }

    /**
     * Rides that seat events of [page] refer to but the cache does not hold, fetched before the page is applied, so
     * the cursor never moves past an event whose ride could not be loaded.
     */
    private suspend fun fetchMissingRides(page: CrewFeedDto): List<RideDto> {
        val created =
            page.items
                .filterIsInstance<RideCreatedEventDto>()
                .map { it.ride.id }
                .toSet()
        return page.items
            .mapNotNull { it.rideId() }
            .distinct()
            .filter { it !in created && rides.ride(it) == null }
            .mapNotNull { rideOrNull(it) }
    }

    /** Null when the server refuses (`4xx`): such a ride cannot be shown, and must not block the feed forever. */
    private suspend fun rideOrNull(rideId: String): RideDto? =
        try {
            api.ride(rideId)
        } catch (e: ApiException) {
            if (e.status !in CLIENT_ERRORS) throw e
            null
        }

    /** Remembers the newest applied event; an empty string stands for "the feed was empty". */
    private suspend fun saveCursor(
        crewId: String,
        cursor: String?,
    ) {
        sync.upsert(SyncStateEntity(SyncKeys.feed(crewId), clock.now().toEpochMilliseconds(), cursor.orEmpty()))
    }

    /** The ride an event changes and the cache must already hold; every event type is named, so a new one is decided. */
    private fun CrewEventDto.rideId(): String? =
        when (this) {
            is SeatTakenEventDto -> rideId

            is SeatReleasedEventDto -> rideId

            is RideCancelledEventDto -> rideId

            // Brings its ride along.
            is RideCreatedEventDto -> null

            is MemberJoinedEventDto, is MemberLeftEventDto, is UnknownCrewEventDto -> null
        }

    private companion object {
        /** The longest page the API gives. */
        const val PAGE_SIZE = ApiLimits.Paging.LIMIT_MAX
        val CLIENT_ERRORS = 400..499
    }
}
