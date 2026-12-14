package io.github.esseckers.pursuitofwind.data.repository

import io.github.esseckers.pursuitofwind.data.internal.local.LocalSettings
import io.github.esseckers.pursuitofwind.data.internal.network.outcome
import io.github.esseckers.pursuitofwind.data.model.AppLanguage
import io.github.esseckers.pursuitofwind.data.model.Outcome
import kotlinx.coroutines.flow.Flow

/**
 * Choices that belong to this device and never go to the server: the app's language, and whether the app already asked
 * for the rider's location. They stay when another user's data replaces the cache.
 */
public class PreferencesRepository internal constructor(
    private val settings: LocalSettings,
) {
    /** The chosen language; [AppLanguage.SYSTEM] until the rider picks one. */
    public val language: Flow<AppLanguage> = settings.language

    public suspend fun setLanguage(language: AppLanguage): Outcome<Unit> = outcome { settings.saveLanguage(language) }

    /**
     * Records that the app is about to ask the rider for their location and succeeds with true only the first time, ever
     * on this device: the system's question is asked once, and a refusal is not asked again. A failure to read or write
     * the setting is a failure here, and the caller does not ask.
     */
    public suspend fun claimLocationAsk(): Outcome<Boolean> = outcome { settings.claimLocationAsk() }
}
