package com.xaarlox.microgrid_ems.data.local

import com.xaarlox.microgrid_ems.data.local.entity.AlarmEntity
import com.xaarlox.microgrid_ems.data.local.entity.EnergyReadingEntity
import com.xaarlox.microgrid_ems.data.local.entity.ForecastHourEntity
import com.xaarlox.microgrid_ems.data.local.entity.SettingsEntity
import com.xaarlox.microgrid_ems.data.local.entity.SourceEntity
import com.xaarlox.microgrid_ems.domain.model.Alarm
import com.xaarlox.microgrid_ems.domain.model.AlarmSeverity
import com.xaarlox.microgrid_ems.domain.model.AlarmType
import com.xaarlox.microgrid_ems.domain.model.EnergySource
import com.xaarlox.microgrid_ems.domain.model.MicrogridSettings
import com.xaarlox.microgrid_ems.domain.model.MicrogridSnapshot
import com.xaarlox.microgrid_ems.domain.model.SourceType
import com.xaarlox.microgrid_ems.domain.model.WeatherHour

/*
 * Mapping between Room entities (data layer) and domain models.
 * Unknown enum values (e.g. after a schema change) fall back to a safe default
 */

private inline fun <reified E : Enum<E>> enumOrDefault(name: String, default: E): E =
    enumValues<E>().firstOrNull { it.name == name } ?: default

fun SourceEntity.toDomain() = EnergySource(
    id = id,
    name = name,
    type = enumOrDefault(type, SourceType.SOLAR),
    ratedPowerKw = ratedPowerKw,
    capacityKwh = capacityKwh,
    isActive = isActive,
    createdAt = createdAt
)

fun EnergySource.toEntity() = SourceEntity(
    id = id,
    name = name,
    type = type.name,
    ratedPowerKw = ratedPowerKw,
    capacityKwh = capacityKwh,
    isActive = isActive,
    createdAt = createdAt
)

fun EnergyReadingEntity.toDomain() = MicrogridSnapshot(
    timestamp = timestamp,
    intervalMinutes = intervalMinutes,
    pvKw = pvKw,
    windKw = windKw,
    loadKw = loadKw,
    batteryKw = batteryKw,
    gridKw = gridKw,
    curtailedKw = curtailedKw,
    unservedKw = unservedKw,
    socPercent = socPercent,
    voltageV = voltageV,
    frequencyHz = frequencyHz,
    gridAvailable = gridAvailable,
    irradianceWm2 = irradianceWm2,
    windSpeedMs = windSpeedMs,
    ambientTempC = ambientTempC
)

fun MicrogridSnapshot.toEntity() = EnergyReadingEntity(
    timestamp = timestamp,
    intervalMinutes = intervalMinutes,
    pvKw = pvKw,
    windKw = windKw,
    loadKw = loadKw,
    batteryKw = batteryKw,
    gridKw = gridKw,
    curtailedKw = curtailedKw,
    unservedKw = unservedKw,
    socPercent = socPercent,
    voltageV = voltageV,
    frequencyHz = frequencyHz,
    gridAvailable = gridAvailable,
    irradianceWm2 = irradianceWm2,
    windSpeedMs = windSpeedMs,
    ambientTempC = ambientTempC
)

fun AlarmEntity.toDomain() = Alarm(
    id = id,
    timestamp = timestamp,
    type = enumOrDefault(type, AlarmType.GRID_LOSS),
    severity = enumOrDefault(severity, AlarmSeverity.WARNING),
    message = message,
    value = value,
    acknowledged = acknowledged
)

fun Alarm.toEntity() = AlarmEntity(
    id = id,
    timestamp = timestamp,
    type = type.name,
    severity = severity.name,
    message = message,
    value = value,
    acknowledged = acknowledged
)

fun SettingsEntity.toDomain() = MicrogridSettings(
    locationName = locationName,
    latitude = latitude,
    longitude = longitude,
    baseLoadKw = baseLoadKw,
    gridLimitKw = gridLimitKw,
    socMinPercent = socMinPercent,
    socMaxPercent = socMaxPercent,
    lowSocAlarmPercent = lowSocAlarmPercent,
    minutesPerTick = minutesPerTick,
    simulationEnabled = simulationEnabled
)

fun MicrogridSettings.toEntity() = SettingsEntity(
    locationName = locationName,
    latitude = latitude,
    longitude = longitude,
    baseLoadKw = baseLoadKw,
    gridLimitKw = gridLimitKw,
    socMinPercent = socMinPercent,
    socMaxPercent = socMaxPercent,
    lowSocAlarmPercent = lowSocAlarmPercent,
    minutesPerTick = minutesPerTick,
    simulationEnabled = simulationEnabled
)

fun ForecastHourEntity.toDomain() = WeatherHour(
    time = time,
    temperatureC = temperatureC,
    irradianceWm2 = irradianceWm2,
    windSpeed10mMs = windSpeed10mMs,
    cloudCoverPercent = cloudCoverPercent
)

fun WeatherHour.toEntity(
    locationKey: String,
    latitude: Double,
    longitude: Double,
    fetchedAt: Long
) =
    ForecastHourEntity(
        locationKey = locationKey,
        time = time,
        latitude = latitude,
        longitude = longitude,
        temperatureC = temperatureC,
        irradianceWm2 = irradianceWm2,
        windSpeed10mMs = windSpeed10mMs,
        cloudCoverPercent = cloudCoverPercent,
        fetchedAt = fetchedAt
    )