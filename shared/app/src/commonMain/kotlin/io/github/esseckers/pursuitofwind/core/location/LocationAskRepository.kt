package io.github.esseckers.pursuitofwind.core.location

import io.github.esseckers.pursuitofwind.data.model.valueOrNull
import io.github.esseckers.pursuitofwind.data.repository.PreferencesRepository

/**
 * Whether the app has asked this device's rider for their location. The question is asked once, ever; the answer is
 * the system's to remember.
 */
internal interface LocationAskRepository {
    /** True only the first time, ever: the caller may ask, and the question is recorded as asked. */
    suspend fun claim(): Boolean
}

/**
 * [LocationAskRepository] over the device's local settings. A setting that cannot be read or written counts as already
 * asked: the app does not ask again and again because its storage fails.
 */
internal class LocationAskRepositoryImpl(
    private val preferences: PreferencesRepository,
) : LocationAskRepository {
    override suspend fun claim(): Boolean = preferences.claimLocationAsk().valueOrNull() ?: false
}
