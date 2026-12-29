package io.github.esseckers.pursuitofwind.data.internal.local

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
internal interface SpotDao {
    @Query("SELECT * FROM spots ORDER BY name")
    fun spots(): Flow<List<SpotEntity>>

    @Query("SELECT * FROM spots")
    suspend fun all(): List<SpotEntity>

    @Query("SELECT * FROM spots WHERE id = :spotId")
    suspend fun spot(spotId: String): SpotEntity?

    @Upsert
    suspend fun upsert(spots: List<SpotEntity>)

    @Query("DELETE FROM spots WHERE id = :spotId")
    suspend fun delete(spotId: String)

    @Query("DELETE FROM spots")
    suspend fun deleteAll()
}

@Dao
internal interface ForecastDao {
    @Query("SELECT * FROM forecast_hours WHERE spotId = :spotId ORDER BY start")
    fun hours(spotId: String): Flow<List<ForecastHourEntity>>

    @Upsert
    suspend fun upsert(hours: List<ForecastHourEntity>)

    @Query("DELETE FROM forecast_hours WHERE spotId = :spotId")
    suspend fun deleteSpot(spotId: String)

    /** The hours of spots the rider no longer has. */
    @Query("DELETE FROM forecast_hours WHERE spotId NOT IN (SELECT id FROM spots)")
    suspend fun deleteWithoutSpot()

    @Query("DELETE FROM forecast_hours")
    suspend fun deleteAll()
}

@Dao
internal interface SyncStateDao {
    @Query("SELECT * FROM sync_state WHERE `key` = :key")
    fun observe(key: String): Flow<SyncStateEntity?>

    @Query("SELECT * FROM sync_state WHERE `key` = :key")
    suspend fun get(key: String): SyncStateEntity?

    @Upsert
    suspend fun upsert(state: SyncStateEntity)

    @Query("DELETE FROM sync_state WHERE `key` = :key")
    suspend fun delete(key: String)

    /** The fetch times of the forecasts of spots the rider no longer has. */
    @Query(
        "DELETE FROM sync_state WHERE `key` LIKE '${SyncKeys.FORECAST_PREFIX}%' " +
            "AND `key` NOT IN (SELECT '${SyncKeys.FORECAST_PREFIX}' || id FROM spots)",
    )
    suspend fun deleteForecastsWithoutSpot()

    @Query("DELETE FROM sync_state")
    suspend fun deleteAll()
}
