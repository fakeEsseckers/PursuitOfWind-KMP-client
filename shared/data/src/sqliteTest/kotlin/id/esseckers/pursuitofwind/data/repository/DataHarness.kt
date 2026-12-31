package id.esseckers.pursuitofwind.data.repository

import androidx.room3.RoomDatabase
import androidx.room3.useReaderConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import id.esseckers.pursuitofwind.data.fake.ControllableClock
import id.esseckers.pursuitofwind.data.internal.local.LocalSettings
import id.esseckers.pursuitofwind.data.internal.local.PursuitOfWindDatabase
import id.esseckers.pursuitofwind.data.internal.local.UserCache
import id.esseckers.pursuitofwind.data.network.NetworkHarness
import io.ktor.client.engine.HttpClientEngine
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlin.uuid.Uuid

/** An in-memory database: on the JVM and on iOS the bundled SQLite driver runs in tests. */
internal expect fun inMemoryDatabaseBuilder(): RoomDatabase.Builder<PursuitOfWindDatabase>

/** A path for a file that does not exist yet, in the platform's temporary directory. */
internal expect fun temporaryFilePath(name: String): String

/**
 * One device: the data layer as the app wires it, on an in-memory database, talking to [engine]. Database and settings
 * run on [dispatcher], the test's, so optimistic steps can be observed between virtual-time delays.
 */
internal class DataHarness(
    engine: HttpClientEngine,
    val clock: ControllableClock,
    dispatcher: CoroutineDispatcher,
) : AutoCloseable {
    private val scope = CoroutineScope(dispatcher + SupervisorJob())

    /** The disk under the database and the settings file; it can fill up or fail. */
    val disk = DeviceDisk()
    val database = PursuitOfWindDatabase.build(inMemoryDatabaseBuilder(), dispatcher, disk.database(BundledSQLiteDriver()))

    /** The settings file as stored, under [settings]. */
    val settingsFile = LocalSettings.dataStore(temporaryFilePath("${Uuid.random()}.preferences_pb"), scope)
    val settings = LocalSettings(disk.settings(settingsFile), scope)
    val userCache = UserCache(database, settings)
    val network = NetworkHarness(engine, onSignedIn = userCache::claimFor)

    val account = AccountRepository(network.session, network.api, userCache, network.clients)
    val profiles = ProfileRepository(network.api, settings, clock)
    val preferences = PreferencesRepository(settings)
    val spots = SpotRepository(network.api, database, settings, clock)
    val forecasts = ForecastRepository(network.api, database, clock)
    val alerts = WindowAlertsRepository(settings)
    val reports = WindReportRepository(network.api, settings, clock)

    override fun close() {
        database.close()
        scope.cancel()
    }
}

private suspend fun DataHarness.query(sql: String): List<String> =
    database.useReaderConnection { connection ->
        connection.usePrepared(sql) { statement ->
            buildList { while (statement.step()) add(statement.getText(0)) }
        }
    }

/** The tables of the cache, without those SQLite, Room and Android keep for themselves. */
internal suspend fun DataHarness.tables(): Set<String> =
    query("SELECT name FROM sqlite_master WHERE type = 'table'")
        .filterNot { it.startsWith("sqlite_") || it == "room_master_table" || it == "android_metadata" }
        .toSet()

internal suspend fun DataHarness.rows(table: String): Int = query("SELECT COUNT(*) FROM $table").single().toInt()
