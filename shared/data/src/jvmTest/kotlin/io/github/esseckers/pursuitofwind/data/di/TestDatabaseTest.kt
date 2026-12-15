package io.github.esseckers.pursuitofwind.data.di

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

/** The in-memory database that tests of the JVM target run on ([inMemoryDatabase]). */
class TestDatabaseTest {
    /**
     * Room loses a connection, and in memory the tables with it, when what uses the database is cancelled while the
     * connection opens. The driver here does exactly that to whatever is using the database when a connection opens,
     * so the test fails with "no such table" unless the one connection was opened before the first use.
     */
    @Test
    fun `the database is open before its first use, so cancelling that use cannot lose its tables`() =
        runBlocking {
            var firstUse: Job? = null
            var opened = 0
            val real = BundledSQLiteDriver()
            val cancellingWhileOpening =
                object : SQLiteDriver by real {
                    override fun open(fileName: String): SQLiteConnection {
                        opened++
                        return real.open(fileName).also { firstUse?.cancel() }
                    }
                }
            val database = inMemoryDatabase(cancellingWhileOpening)
            try {
                firstUse = launch(start = CoroutineStart.LAZY) { database.syncState().get("any") }
                firstUse.join()

                assertNull(database.syncState().get("any"))
                assertFalse(firstUse.isCancelled)
                assertEquals(1, opened)
            } finally {
                database.close()
            }
        }
}
