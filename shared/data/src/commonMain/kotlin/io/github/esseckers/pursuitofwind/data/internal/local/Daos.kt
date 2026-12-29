package io.github.esseckers.pursuitofwind.data.internal.local

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
internal interface SpotDao {
    @Query("SELECT * FROM spots ORDER BY name")
    fun spots(): Flow<List<SpotEntity>>

    @Query(
        "SELECT spots.*, my_spots.driveMinutes, my_spots.favorite FROM my_spots " +
            "JOIN spots ON spots.id = my_spots.spotId ORDER BY spots.name",
    )
    fun mySpots(): Flow<List<MySpotRow>>

    @Upsert
    suspend fun upsertSpots(spots: List<SpotEntity>)

    @Upsert
    suspend fun upsertMySpots(mySpots: List<MySpotEntity>)

    @Query("DELETE FROM my_spots WHERE spotId = :spotId")
    suspend fun deleteMySpot(spotId: String)

    @Query("DELETE FROM my_spots")
    suspend fun deleteMySpots()
}

@Dao
internal interface ForecastDao {
    @Query("SELECT * FROM forecast_hours WHERE spotId = :spotId ORDER BY start")
    fun hours(spotId: String): Flow<List<ForecastHourEntity>>

    @Upsert
    suspend fun upsert(hours: List<ForecastHourEntity>)

    @Query("DELETE FROM forecast_hours WHERE spotId = :spotId")
    suspend fun deleteSpot(spotId: String)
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

    /** Every key that belongs to the user: all but those of the catalog and forecasts (`CacheOwnershipTest` checks it). */
    @Query("DELETE FROM sync_state WHERE `key` != '${SyncKeys.CATALOG}' AND `key` NOT LIKE '${SyncKeys.FORECAST_PREFIX}%'")
    suspend fun deleteUserState()
}
