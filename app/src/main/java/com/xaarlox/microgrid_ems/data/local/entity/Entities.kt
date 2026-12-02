package com.xaarlox.microgrid_ems.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** Registry asset (PV, wind, BESS). The type is stored as the enum name */
@Entity(tableName = "energy_sources")
data class SourceEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val type: String,
    val ratedPowerKw: Double,
    val capacityKwh: Double,
    val isActive: Boolean,
    val createdAt: Long
)

/** Measurement (microgrid state snapshot) for an interval of intervalMinutes */
@Entity(
    tableName = "energy_readings",
    indices = [Index(value = ["timestamp"])]
)
data class EnergyReadingEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val timestamp: Long,
    val intervalMinutes: Int,
    val pvKw: Double,            // kW
    val windKw: Double,          // kW
    val loadKw: Double,          // kW
    val batteryKw: Double,       // kW, + charge / − discharge
    val gridKw: Double,          // kW, + import / − export
    val curtailedKw: Double,     // kW
    val unservedKw: Double,      // kW
    val socPercent: Double,      // %
    val voltageV: Double,        // V
    val frequencyHz: Double,     // Hz
    val gridAvailable: Boolean,
    val irradianceWm2: Double,   // W/m²
    val windSpeedMs: Double,     // m/s
    val ambientTempC: Double     // °C
)

/** Alarm log event */
@Entity(
    tableName = "alarm_events",
    indices = [Index(value = ["timestamp"])]
)
data class AlarmEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val timestamp: Long,
    val type: String,
    val severity: String,
    val message: String,
    val value: Double,
    val acknowledged: Boolean
)

/** Cached forecast hour for location [locationKey] */
@Entity(
    tableName = "forecast_hours",
    primaryKeys = ["locationKey", "time"]
)
data class ForecastHourEntity(
    val locationKey: String,
    val time: String,
    val latitude: Double,
    val longitude: Double,
    val temperatureC: Double,
    val irradianceWm2: Double,
    val windSpeed10mMs: Double,
    val cloudCoverPercent: Double,
    val fetchedAt: Long
)

/** Microgrid settings — a single-row table (id = 0) */
@Entity(tableName = "settings")
data class SettingsEntity(
    @PrimaryKey
    val id: Int = SINGLE_ROW_ID,
    val locationName: String,
    val latitude: Double,
    val longitude: Double,
    val baseLoadKw: Double,
    val gridLimitKw: Double,
    val socMinPercent: Double,
    val socMaxPercent: Double,
    val lowSocAlarmPercent: Double,
    val minutesPerTick: Int,
    val simulationEnabled: Boolean
) {
    companion object {
        const val SINGLE_ROW_ID = 0
    }
}