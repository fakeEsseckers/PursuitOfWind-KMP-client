package io.github.esseckers.pursuitofwind.data.internal.local

import androidx.room3.Embedded
import androidx.room3.Entity
import androidx.room3.PrimaryKey

// Cache tables. Instants are epoch milliseconds; nested lists are JSON in the contract's format (ContractJson), which
// keeps the schema flat without type converters.

/**
 * A spot from the catalog or from the rider's followed spots. Sectors are JSON lists of `SectorDto`; [createdBy] is a
 * user id, [createdAtMillis] when the spot was added.
 */
@Entity(tableName = "spots")
internal data class SpotEntity(
    @PrimaryKey val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val timeZone: String,
    val rideableSectors: String,
    val dangerSectors: String,
    val waterBearingDeg: Double,
    val createdBy: String,
    val createdAtMillis: Long,
)

@Entity(tableName = "my_spots")
internal data class MySpotEntity(
    @PrimaryKey val spotId: String,
    val driveMinutes: Int,
    val favorite: Boolean,
)

/** A followed spot joined with its details. */
internal data class MySpotRow(
    @Embedded val spot: SpotEntity,
    val driveMinutes: Int,
    val favorite: Boolean,
)

/** One forecast hour of one spot; [models] is a JSON list of `ModelWindDto`. */
@Entity(tableName = "forecast_hours", primaryKeys = ["spotId", "start"])
internal data class ForecastHourEntity(
    val spotId: String,
    val start: Long,
    val models: String,
    val precipitationMm: Double,
    val temperatureC: Double,
    val thunderRisk: String,
    val isDaylight: Boolean,
)

/** When something was last fetched ([updatedAt]). */
@Entity(tableName = "sync_state")
internal data class SyncStateEntity(
    @PrimaryKey val key: String,
    val updatedAt: Long,
)

/** Keys of [SyncStateEntity]. */
internal object SyncKeys {
    const val CATALOG = "catalog"
    const val MY_SPOTS = "my_spots"
    const val FORECAST_PREFIX = "forecast/"

    fun forecast(spotId: String): String = "$FORECAST_PREFIX$spotId"
}
