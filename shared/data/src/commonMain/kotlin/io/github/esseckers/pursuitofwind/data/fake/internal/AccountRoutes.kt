package io.github.esseckers.pursuitofwind.data.fake.internal

import io.github.esseckers.pursuitofwind.contract.MemberLeftEventDto
import io.github.esseckers.pursuitofwind.contract.MemberRoleDto
import io.github.esseckers.pursuitofwind.contract.RideStatusDto
import kotlin.time.Instant

/** `DELETE /v1/me`: the rider deletes their account. */
internal class AccountRoutes(
    private val state: FakeState,
) {
    fun delete(call: FakeCall): FakeResponse {
        state.deleteAccount(call.userId, call.now)
        return noContent()
    }
}

/**
 * Removes [userId] as the spec's `deleteAccount` describes. Crews come first, while the rider's name is still known to
 * the events written for the leaving; then what belongs to the user alone. The spots the rider added stay in the
 * catalog with their `createdBy`; ids are never reused, so nobody can ever change them again.
 */
internal fun FakeState.deleteAccount(
    userId: String,
    at: Instant,
) {
    crews.values
        .filter { crew -> crew.members.any { it.userId == userId } }
        .sortedBy { it.createdAt }
        .forEach { leaveCrew(it, userId, at) }
    profiles.remove(userId)
    followedSpots.remove(userId)
    pushTokens.remove(userId)
    accessTokens.values.removeAll { it.userId == userId }
    refreshTokens.values.removeAll { it == userId }
    idempotency.keys.removeAll { it.userId == userId }
    installations.values.removeAll { it == userId }
    users.remove(userId)
}

/**
 * In the order the feed shows: the rides [userId] offers that have not ended are cancelled, the seats they hold in rides
 * that have not ended are given back, then the leaving, with the new owner when [userId] owned the crew (the member who
 * joined earliest; members are kept in the order they joined). A crew nobody is left in is removed with its rides.
 */
private fun FakeState.leaveCrew(
    crew: Crew,
    userId: String,
    at: Instant,
) {
    val coming = rides.values.filter { it.crewId == crew.id && it.plan.windowEnd > at }.sortedBy { it.createdAt }
    coming.filter { it.driverId == userId }.forEach { cancelRide(it, crew, userId, at) }
    coming.filter { it.status == RideStatusDto.SCHEDULED }.forEach { releaseSeat(it, crew, userId, at) }
    val leaving = crew.members.first { it.userId == userId }
    crew.members.remove(leaving)
    val newOwner = if (leaving.role == MemberRoleDto.OWNER) crew.members.minByOrNull { it.joinedAt } else null
    newOwner?.role = MemberRoleDto.OWNER
    if (crew.members.isEmpty()) {
        crews.remove(crew.id)
        rides.values.removeAll { it.crewId == crew.id }
    } else {
        addEvent(crew) { id -> MemberLeftEventDto(id, crew.id, at, person(userId), newOwner?.userId) }
    }
}
