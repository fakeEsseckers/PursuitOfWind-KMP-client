package io.github.esseckers.pursuitofwind.data.fake.internal

/** `DELETE /v1/me`: the rider deletes their account. */
internal class AccountRoutes(
    private val state: FakeState,
) {
    fun delete(call: FakeCall): FakeResponse {
        state.deleteAccount(call.userId)
        return noContent()
    }
}

/**
 * Removes [userId] as the spec's `deleteAccount` describes. The spots the rider added stay in the catalog with their
 * `createdBy`; ids are never reused, so nobody can ever change them again.
 */
internal fun FakeState.deleteAccount(userId: String) {
    profiles.remove(userId)
    followedSpots.remove(userId)
    accessTokens.values.removeAll { it.userId == userId }
    refreshTokens.values.removeAll { it == userId }
    idempotency.keys.removeAll { it.userId == userId }
    installations.values.removeAll { it == userId }
}
