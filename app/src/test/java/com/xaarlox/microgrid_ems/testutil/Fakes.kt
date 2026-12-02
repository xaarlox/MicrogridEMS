package com.xaarlox.microgrid_ems.testutil

import com.xaarlox.microgrid_ems.data.local.dao.ForecastDao
import com.xaarlox.microgrid_ems.data.local.dao.SourceDao
import com.xaarlox.microgrid_ems.data.local.entity.ForecastHourEntity
import com.xaarlox.microgrid_ems.data.local.entity.SourceEntity
import com.xaarlox.microgrid_ems.data.remote.OpenMeteoApi
import com.xaarlox.microgrid_ems.data.remote.dto.HourlyDto
import com.xaarlox.microgrid_ems.data.remote.dto.OpenMeteoResponse
import com.xaarlox.microgrid_ems.domain.model.Alarm
import com.xaarlox.microgrid_ems.domain.model.EnergySource
import com.xaarlox.microgrid_ems.domain.model.FaultState
import com.xaarlox.microgrid_ems.domain.model.ForecastResult
import com.xaarlox.microgrid_ems.domain.model.InstalledCapacity
import com.xaarlox.microgrid_ems.domain.model.MicrogridSettings
import com.xaarlox.microgrid_ems.domain.model.MicrogridSnapshot
import com.xaarlox.microgrid_ems.domain.repository.AlarmRepository
import com.xaarlox.microgrid_ems.domain.repository.ForecastRepository
import com.xaarlox.microgrid_ems.domain.repository.ReadingRepository
import com.xaarlox.microgrid_ems.domain.repository.SettingsRepository
import com.xaarlox.microgrid_ems.domain.repository.SourceRepository
import com.xaarlox.microgrid_ems.domain.simulation.MicrogridMonitor
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/* Fake repositories (for ViewModel tests) */

class FakeSourceRepository(initial: List<EnergySource> = emptyList()) : SourceRepository {
    val sources = MutableStateFlow(initial)
    var failNextOperation = false
    private var nextId = (initial.maxOfOrNull { it.id } ?: 0L) + 1

    private fun maybeFail() {
        if (failNextOperation) {
            failNextOperation = false
            throw IllegalStateException("database is locked")
        }
    }

    override fun observeSources(): Flow<List<EnergySource>> = sources
    override suspend fun getSource(id: Long) = sources.value.firstOrNull { it.id == id }

    override suspend fun save(source: EnergySource): Long {
        maybeFail()
        return if (source.id == 0L) {
            val id = nextId++
            sources.update { it + source.copy(id = id) }
            id
        } else {
            sources.update { list -> list.map { if (it.id == source.id) source else it } }
            source.id
        }
    }

    override suspend fun delete(id: Long) {
        maybeFail()
        sources.update { list -> list.filterNot { it.id == id } }
    }

    override suspend fun setActive(id: Long, active: Boolean) {
        maybeFail()
        sources.update { list -> list.map { if (it.id == id) it.copy(isActive = active) else it } }
    }

    override suspend fun seedDefaultsIfEmpty() = Unit
}

class FakeReadingRepository(initial: List<MicrogridSnapshot> = emptyList()) : ReadingRepository {
    val readings = MutableStateFlow(initial)

    override suspend fun save(snapshot: MicrogridSnapshot) = readings.update { it + snapshot }
    override suspend fun getLatest() = readings.value.maxByOrNull { it.timestamp }
    override suspend fun getRecent(limit: Int) =
        readings.value.sortedBy { it.timestamp }.takeLast(limit)

    override fun observeWindow(windowMillis: Long): Flow<List<MicrogridSnapshot>> =
        readings.map { list ->
            val max = list.maxOfOrNull { it.timestamp } ?: return@map emptyList()
            list.filter { it.timestamp > max - windowMillis }.sortedBy { it.timestamp }
        }

    override suspend fun deleteOlderThan(timestamp: Long) =
        readings.update { list -> list.filter { it.timestamp >= timestamp } }

    override suspend fun clear() = readings.update { emptyList() }
}

class FakeAlarmRepository(initial: List<Alarm> = emptyList()) : AlarmRepository {
    val alarms = MutableStateFlow(initial)
    private var nextId = (initial.maxOfOrNull { it.id } ?: 0L) + 1

    override fun observeAlarms(): Flow<List<Alarm>> =
        alarms.map { list -> list.sortedByDescending { it.timestamp } }

    override fun observeUnacknowledgedCount(): Flow<Int> =
        alarms.map { list -> list.count { !it.acknowledged } }

    override suspend fun add(alarms: List<Alarm>) =
        this.alarms.update { it + alarms.map { a -> a.copy(id = nextId++) } }

    override suspend fun acknowledge(id: Long) =
        alarms.update { list -> list.map { if (it.id == id) it.copy(acknowledged = true) else it } }

    override suspend fun acknowledgeAll() =
        alarms.update { list -> list.map { it.copy(acknowledged = true) } }

    override suspend fun clear() = alarms.update { emptyList() }
}

class FakeSettingsRepository(initial: MicrogridSettings = MicrogridSettings()) :
    SettingsRepository {
    val state = MutableStateFlow(initial)
    var updateCalls = 0
    override val settings: Flow<MicrogridSettings> = state
    override suspend fun get() = state.value
    override suspend fun update(settings: MicrogridSettings) {
        updateCalls++
        state.value = settings
    }
}

class FakeForecastRepository(var result: ForecastResult) : ForecastRepository {
    val calls = mutableListOf<Triple<Double, Double, Boolean>>()
    override suspend fun getForecast(
        latitude: Double,
        longitude: Double,
        forceRefresh: Boolean
    ): ForecastResult {
        calls += Triple(latitude, longitude, forceRefresh)
        return result
    }
}

class FakeMonitor : MicrogridMonitor {
    override val latest = MutableStateFlow<MicrogridSnapshot?>(null)
    override val history = MutableStateFlow<List<MicrogridSnapshot>>(emptyList())
    override val faults = MutableStateFlow(FaultState())
    override val capacity = MutableStateFlow(InstalledCapacity())
    override val lastError = MutableStateFlow<String?>(null)
    override fun updateFaults(transform: (FaultState) -> FaultState) = faults.update(transform)
}

/* Fake DAOs and API (for repository tests) */

class FakeSourceDao : SourceDao {
    private val rows = MutableStateFlow<List<SourceEntity>>(emptyList())
    private var nextId = 1L

    override fun observeAll(): Flow<List<SourceEntity>> =
        rows.map { list -> list.sortedBy { it.createdAt } }

    override suspend fun getById(id: Long) = rows.value.firstOrNull { it.id == id }
    override suspend fun count() = rows.value.size

    override suspend fun insert(source: SourceEntity): Long {
        val id = nextId++
        rows.update { it + source.copy(id = id) }
        return id
    }

    override suspend fun insertAll(sources: List<SourceEntity>) {
        sources.forEach { insert(it) }
    }

    override suspend fun update(
        id: Long,
        name: String,
        type: String,
        ratedPowerKw: Double,
        capacityKwh: Double,
        isActive: Boolean
    ): Int {
        val exists = rows.value.any { it.id == id }
        rows.update { list ->
            list.map {
                if (it.id == id) it.copy(
                    name = name, type = type, ratedPowerKw = ratedPowerKw,
                    capacityKwh = capacityKwh, isActive = isActive
                ) else it
            }
        }
        return if (exists) 1 else 0
    }

    override suspend fun setActive(id: Long, active: Boolean): Int {
        rows.update { list -> list.map { if (it.id == id) it.copy(isActive = active) else it } }
        return 1
    }

    override suspend fun deleteById(id: Long): Int {
        val before = rows.value.size
        rows.update { list -> list.filterNot { it.id == id } }
        return before - rows.value.size
    }
}

class FakeForecastDao : ForecastDao() {
    val rows = mutableListOf<ForecastHourEntity>()
    var failReads = false

    override suspend fun getForLocation(locationKey: String): List<ForecastHourEntity> {
        if (failReads) throw IllegalStateException("disk I/O error")
        return rows.filter { it.locationKey == locationKey }.sortedBy { it.time }
    }

    override suspend fun deleteForLocation(locationKey: String) {
        rows.removeAll { it.locationKey == locationKey }
    }

    override suspend fun insertAll(hours: List<ForecastHourEntity>) {
        rows.removeAll { old -> hours.any { it.locationKey == old.locationKey && it.time == old.time } }
        rows.addAll(hours)
    }
}

class FakeOpenMeteoApi(var response: OpenMeteoResponse = sampleResponse()) : OpenMeteoApi {
    var error: Exception? = null
    var calls = 0

    override suspend fun getForecast(
        latitude: Double, longitude: Double, hourly: String,
        forecastDays: Int, timezone: String, windSpeedUnit: String
    ): OpenMeteoResponse {
        calls++
        error?.let { throw it }
        return response
    }

    companion object {
        /** Two days of 24 hours: sinusoidal daytime irradiance, 8 m/s wind */
        fun sampleResponse(): OpenMeteoResponse {
            val times = (0 until 48).map { i ->
                val day = if (i < 24) "2026-12-02" else "2026-12-03"
                "${day}T${(i % 24).toString().padStart(2, '0')}:00"
            }
            val radiation = (0 until 48).map { i ->
                val h = i % 24
                if (h in 8..16) 400.0 * kotlin.math.sin(Math.PI * (h - 8) / 8.0) else 0.0
            }
            return OpenMeteoResponse(
                latitude = 50.45,
                longitude = 30.52,
                hourly = HourlyDto(
                    time = times,
                    temperature = List(48) { 2.0 },
                    radiation = radiation,
                    windSpeed = List(48) { 8.0 },
                    cloudCover = List(48) { 40.0 }
                )
            )
        }
    }
}

/* Test data */

fun snapshot(
    timestamp: Long = 0L,
    intervalMinutes: Int = 60,
    pvKw: Double = 0.0,
    windKw: Double = 0.0,
    loadKw: Double = 0.0,
    batteryKw: Double = 0.0,
    gridKw: Double = 0.0,
    curtailedKw: Double = 0.0,
    unservedKw: Double = 0.0,
    socPercent: Double = 50.0,
    voltageV: Double = 230.0,
    frequencyHz: Double = 50.0,
    gridAvailable: Boolean = true
) = MicrogridSnapshot(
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
    irradianceWm2 = 0.0,
    windSpeedMs = 0.0,
    ambientTempC = 0.0
)