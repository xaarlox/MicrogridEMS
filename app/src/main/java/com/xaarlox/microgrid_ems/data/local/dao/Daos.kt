package com.xaarlox.microgrid_ems.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.xaarlox.microgrid_ems.data.local.entity.AlarmEntity
import com.xaarlox.microgrid_ems.data.local.entity.EnergyReadingEntity
import com.xaarlox.microgrid_ems.data.local.entity.ForecastHourEntity
import com.xaarlox.microgrid_ems.data.local.entity.SettingsEntity
import com.xaarlox.microgrid_ems.data.local.entity.SourceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface SourceDao {
    @Query("SELECT * FROM energy_sources ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<SourceEntity>>

    @Query("SELECT * FROM energy_sources WHERE id = :id")
    suspend fun getById(id: Long): SourceEntity?

    @Query("SELECT COUNT(*) FROM energy_sources")
    suspend fun count(): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(source: SourceEntity): Long

    @Insert
    suspend fun insertAll(sources: List<SourceEntity>)

    @Query(
        "UPDATE energy_sources SET name = :name, type = :type, ratedPowerKw = :ratedPowerKw, " +
                "capacityKwh = :capacityKwh, isActive = :isActive WHERE id = :id"
    )
    suspend fun update(
        id: Long,
        name: String,
        type: String,
        ratedPowerKw: Double,
        capacityKwh: Double,
        isActive: Boolean
    ): Int

    @Query("UPDATE energy_sources SET isActive = :active WHERE id = :id")
    suspend fun setActive(id: Long, active: Boolean): Int

    @Query("DELETE FROM energy_sources WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}

@Dao
interface ReadingDao {
    @Insert
    suspend fun insert(reading: EnergyReadingEntity): Long

    @Query("SELECT * FROM energy_readings ORDER BY timestamp DESC LIMIT 1")
    suspend fun getLatest(): EnergyReadingEntity?

    @Query("SELECT * FROM (SELECT * FROM energy_readings ORDER BY timestamp DESC LIMIT :limit) ORDER BY timestamp ASC")
    suspend fun getRecent(limit: Int): List<EnergyReadingEntity>

    /** Records within the last windowMillis ms relative to the newest record (simulated time) */
    @Query(
        "SELECT * FROM energy_readings WHERE timestamp > " +
                "(SELECT MAX(timestamp) FROM energy_readings) - :windowMillis ORDER BY timestamp ASC"
    )
    fun observeWindow(windowMillis: Long): Flow<List<EnergyReadingEntity>>

    @Query("DELETE FROM energy_readings WHERE timestamp < :timestamp")
    suspend fun deleteOlderThan(timestamp: Long): Int

    @Query("DELETE FROM energy_readings")
    suspend fun deleteAll()
}

@Dao
interface AlarmDao {
    @Insert
    suspend fun insertAll(alarms: List<AlarmEntity>)

    @Query("SELECT * FROM alarm_events ORDER BY timestamp DESC, id DESC LIMIT 500")
    fun observeAll(): Flow<List<AlarmEntity>>

    @Query("SELECT COUNT(*) FROM alarm_events WHERE acknowledged = 0")
    fun observeUnacknowledgedCount(): Flow<Int>

    @Query("UPDATE alarm_events SET acknowledged = 1 WHERE id = :id")
    suspend fun acknowledge(id: Long)

    @Query("UPDATE alarm_events SET acknowledged = 1 WHERE acknowledged = 0")
    suspend fun acknowledgeAll()

    @Query("DELETE FROM alarm_events")
    suspend fun deleteAll()
}

@Dao
abstract class ForecastDao {
    @Query("SELECT * FROM forecast_hours WHERE locationKey = :locationKey ORDER BY time ASC")
    abstract suspend fun getForLocation(locationKey: String): List<ForecastHourEntity>

    @Query("DELETE FROM forecast_hours WHERE locationKey = :locationKey")
    abstract suspend fun deleteForLocation(locationKey: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertAll(hours: List<ForecastHourEntity>)

    /** Atomically replaces the forecast cache for a location */
    @Transaction
    open suspend fun replaceForLocation(locationKey: String, hours: List<ForecastHourEntity>) {
        deleteForLocation(locationKey)
        insertAll(hours)
    }
}

@Dao
interface SettingsDao {
    @Query("SELECT * FROM settings WHERE id = ${SettingsEntity.SINGLE_ROW_ID}")
    fun observe(): Flow<SettingsEntity?>

    @Query("SELECT * FROM settings WHERE id = ${SettingsEntity.SINGLE_ROW_ID}")
    suspend fun get(): SettingsEntity?

    @Upsert
    suspend fun upsert(settings: SettingsEntity)
}