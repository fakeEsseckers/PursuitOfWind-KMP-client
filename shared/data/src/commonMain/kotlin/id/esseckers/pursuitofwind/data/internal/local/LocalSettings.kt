package id.esseckers.pursuitofwind.data.internal.local

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import id.esseckers.pursuitofwind.contract.ContractJson
import id.esseckers.pursuitofwind.contract.RiderProfileDto
import id.esseckers.pursuitofwind.data.internal.mapping.UnsentWindReport
import id.esseckers.pursuitofwind.data.internal.mapping.cachedProfile
import id.esseckers.pursuitofwind.data.internal.mapping.notifiedWindows
import id.esseckers.pursuitofwind.data.internal.mapping.plannedSessions
import id.esseckers.pursuitofwind.data.internal.mapping.plannedSessionsToStored
import id.esseckers.pursuitofwind.data.internal.mapping.toStored
import id.esseckers.pursuitofwind.data.internal.mapping.unsentWindReports
import id.esseckers.pursuitofwind.data.internal.mapping.unsentWindReportsToStored
import id.esseckers.pursuitofwind.data.model.AppLanguage
import id.esseckers.pursuitofwind.data.model.NotifiedWindow
import id.esseckers.pursuitofwind.data.model.PlannedSession
import id.esseckers.pursuitofwind.engine.model.SpotId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import okio.Path.Companion.toPath
import kotlin.time.Instant

/** The profile as last fetched; [profile] is null when the server had none. */
internal data class StoredProfile(
    val profile: RiderProfileDto?,
    val updatedAt: Instant,
)

/**
 * Small values in DataStore Preferences: the rider's profile, the id of the user the cache belongs to, the app's
 * language, whether the app asked for the rider's location, whether the rider asked to be told about new session
 * windows, whether the rider rents kites, the spots left out of the forecast, the windows already announced, and the
 * sessions to ask the rider about with their answers on the way to the server.
 */
@Suppress("TooManyFunctions") // One save per stored value.
internal class LocalSettings(
    private val store: DataStore<Preferences>,
    private val scope: CoroutineScope? = null,
) : AutoCloseable {
    /**
     * Null until the profile was fetched once. A stored profile that cannot be read at all counts as never fetched, so
     * the next refresh replaces it; a failure to read the file is a [StorageException].
     */
    val profile: Flow<StoredProfile?> = store.data.storageErrors().map { it.storedProfile() }

    /**
     * The profile and the rental choice from the same read of the file, so a pair that never stood in it together
     * (the old profile with the choice of a deleted account) is never seen. Fails like [profile].
     */
    val profileWithRentalKites: Flow<Pair<StoredProfile?, Boolean>> =
        store.data.storageErrors().map { it.storedProfile() to (it[RENTAL_KITES] ?: false) }

    /** The app's language; a device choice, so a new owner of the cache keeps it. */
    val language: Flow<AppLanguage> = store.data.map { AppLanguage.of(it[LANGUAGE]) }.storageErrors()

    /** Whether the rider asked to be told about new session windows: off until then, and a device choice too. */
    val windowAlerts: Flow<Boolean> = store.data.map { it[WINDOW_ALERTS] ?: false }.storageErrors()

    /** Whether the rider rents kites where they are: off until the rider says so, and a device choice too. */
    val rentalKites: Flow<Boolean> = store.data.map { it[RENTAL_KITES] ?: false }.storageErrors()

    /** The spots the rider took out of Today's forecast. A spot is in it until the rider says otherwise. */
    val spotsLeftOut: Flow<Set<SpotId>> =
        store.data.map { preferences -> preferences[SPOTS_LEFT_OUT].orEmpty().mapTo(mutableSetOf(), ::SpotId) }.storageErrors()

    /** The sessions to ask the rider about; none when nothing was stored or it cannot be read. */
    val plannedSessions: Flow<List<PlannedSession>> = store.data.map { it.plannedSessions() }.storageErrors()

    private fun Preferences.storedProfile(): StoredProfile? =
        this[PROFILE_UPDATED_AT]?.let { updatedAt ->
            val stored = this[PROFILE]
            val profile = stored?.let(::cachedProfile)
            if (stored != null && profile == null) null else StoredProfile(profile, Instant.fromEpochMilliseconds(updatedAt))
        }

    suspend fun saveProfile(
        profile: RiderProfileDto?,
        updatedAt: Instant,
    ) {
        storage {
            store.edit { preferences ->
                if (profile == null) {
                    preferences.remove(PROFILE)
                } else {
                    preferences[PROFILE] = ContractJson.encodeToString(RiderProfileDto.serializer(), profile)
                }
                preferences[PROFILE_UPDATED_AT] = updatedAt.toEpochMilliseconds()
            }
        }
    }

    suspend fun saveLanguage(language: AppLanguage) {
        storage {
            store.edit { preferences ->
                val tag = language.tag
                if (tag == null) preferences.remove(LANGUAGE) else preferences[LANGUAGE] = tag
            }
        }
    }

    /**
     * Records that the app asked the rider for their location, and says whether this was the first time: the question
     * is asked once, ever, so a refusal is not asked again. Read and written in one edit, so two screens opening at
     * once cannot both ask. A device choice, kept when another user's data replaces the cache.
     */
    suspend fun claimLocationAsk(): Boolean =
        storage {
            var first = false
            store.edit { preferences ->
                first = preferences[LOCATION_ASKED] != true
                preferences[LOCATION_ASKED] = true
            }
            first
        }

    suspend fun saveWindowAlerts(enabled: Boolean) {
        storage { store.edit { preferences -> preferences[WINDOW_ALERTS] = enabled } }
    }

    suspend fun saveRentalKites(enabled: Boolean) {
        storage { store.edit { preferences -> preferences[RENTAL_KITES] = enabled } }
    }

    suspend fun saveLeftOut(
        spotId: SpotId,
        leftOut: Boolean,
    ) {
        storage {
            store.edit { preferences ->
                val before = preferences[SPOTS_LEFT_OUT].orEmpty()
                preferences[SPOTS_LEFT_OUT] = if (leftOut) before + spotId.value else before - spotId.value
            }
        }
    }

    /** The windows the rider was told about; none when nothing was stored or it cannot be read. */
    suspend fun notifiedWindows(): List<NotifiedWindow> =
        storage {
            val stored = store.data.first()[NOTIFIED_WINDOWS]
            stored?.let(::notifiedWindows).orEmpty()
        }

    suspend fun saveNotifiedWindows(windows: List<NotifiedWindow>) {
        storage { store.edit { preferences -> preferences[NOTIFIED_WINDOWS] = windows.toStored() } }
    }

    /** Files the windows announced at the spot [from] under [to], in one edit of the file. */
    suspend fun moveNotifiedWindows(
        from: SpotId,
        to: SpotId,
    ) {
        storage {
            store.edit { preferences ->
                val stored = preferences[NOTIFIED_WINDOWS]?.let(::notifiedWindows) ?: return@edit
                preferences[NOTIFIED_WINDOWS] = stored.map { if (it.spotId == from) it.copy(spotId = to) else it }.toStored()
            }
        }
    }

    /** Replaces the sessions to ask about by what [change] makes of them, in one edit of the file. */
    suspend fun updatePlannedSessions(change: (List<PlannedSession>) -> List<PlannedSession>) {
        storage { store.edit { it[PLANNED_SESSIONS] = plannedSessionsToStored(change(it.plannedSessions())) } }
    }

    /** Keeps [report] to be sent and [remaining] of the sessions to ask about, in one edit: neither is there without the other. */
    suspend fun answerPlannedSession(
        report: UnsentWindReport,
        remaining: (List<PlannedSession>) -> List<PlannedSession>,
    ) {
        storage {
            store.edit {
                it[PLANNED_SESSIONS] = plannedSessionsToStored(remaining(it.plannedSessions()))
                it[UNSENT_WIND_REPORTS] = unsentWindReportsToStored(it.unsentWindReports() + report)
            }
        }
    }

    /** The answers the server has not confirmed yet, in the order the rider gave them. */
    suspend fun unsentWindReports(): List<UnsentWindReport> = storage { store.data.first().unsentWindReports() }

    suspend fun removeUnsentWindReport(key: String) {
        storage {
            store.edit { preferences ->
                preferences[UNSENT_WIND_REPORTS] = unsentWindReportsToStored(preferences.unsentWindReports().filterNot { it.key == key })
            }
        }
    }

    private fun Preferences.plannedSessions(): List<PlannedSession> = this[PLANNED_SESSIONS]?.let(::plannedSessions).orEmpty()

    private fun Preferences.unsentWindReports(): List<UnsentWindReport> = this[UNSENT_WIND_REPORTS]?.let(::unsentWindReports).orEmpty()

    /** The user whose data the cache holds, null on a fresh install. */
    suspend fun cacheOwner(): String? = storage { store.data.first()[CACHE_OWNER] }

    /**
     * Drops the profile, the choice of spots for the forecast, the announced windows and the questions about the wind with
     * their answers, and records [userId] as the new owner of the cache.
     */
    suspend fun switchOwner(userId: String) {
        storage {
            store.edit { preferences ->
                USER_KEYS.forEach { preferences.remove(it) }
                preferences[CACHE_OWNER] = userId
            }
        }
    }

    /**
     * Drops what belongs to the account that was deleted: the profile, the choice of spots for the forecast, the
     * announced windows, the questions about the wind with their answers and the owner of the cache, and turns "tell me
     * about new windows" and "I rent kites" off. The alerts go off first, since they are what can still act for the
     * user. The language and the location question stay: they are the phone's.
     */
    suspend fun forgetUser() {
        storage {
            store.edit { preferences ->
                preferences[WINDOW_ALERTS] = false
                preferences[RENTAL_KITES] = false
                USER_KEYS.forEach { preferences.remove(it) }
                preferences.remove(CACHE_OWNER)
            }
        }
    }

    /** Stops the store, so another one can open the same file (when the Koin graph is closed and started again). */
    override fun close() {
        scope?.cancel()
    }

    companion object {
        private val PROFILE = stringPreferencesKey("profile")
        private val PROFILE_UPDATED_AT = longPreferencesKey("profile_updated_at")
        private val CACHE_OWNER = stringPreferencesKey("cache_owner")
        private val LANGUAGE = stringPreferencesKey("language")
        private val WINDOW_ALERTS = booleanPreferencesKey("window_alerts")
        private val RENTAL_KITES = booleanPreferencesKey("rental_kites")
        private val LOCATION_ASKED = booleanPreferencesKey("location_asked")
        private val NOTIFIED_WINDOWS = stringPreferencesKey("notified_windows")
        private val SPOTS_LEFT_OUT = stringSetPreferencesKey("spots_left_out")
        private val PLANNED_SESSIONS = stringPreferencesKey("planned_sessions")
        private val UNSENT_WIND_REPORTS = stringPreferencesKey("unsent_wind_reports")

        /**
         * What belongs to the user, dropped for a new owner; the language, the alerts choice, the rental kites choice,
         * the location question and the owner are the device's.
         */
        private val USER_KEYS =
            listOf(PROFILE, PROFILE_UPDATED_AT, NOTIFIED_WINDOWS, SPOTS_LEFT_OUT, PLANNED_SESSIONS, UNSENT_WIND_REPORTS)

        /**
         * One open store per file per process: open it once (Koin `single`) and [close] it before opening the file
         * again. A corrupt file starts over empty; it only holds values that can be fetched again. Tests pass a
         * [scope] on their dispatcher so reads and writes run in virtual time.
         */
        fun open(
            path: String,
            scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
        ): LocalSettings = LocalSettings(dataStore(path, scope), scope)

        /** The DataStore behind [open]; tests wrap it to make it fail. */
        fun dataStore(
            path: String,
            scope: CoroutineScope,
        ): DataStore<Preferences> =
            PreferenceDataStoreFactory.createWithPath(
                corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
                scope = scope,
                produceFile = { path.toPath() },
            )
    }
}
