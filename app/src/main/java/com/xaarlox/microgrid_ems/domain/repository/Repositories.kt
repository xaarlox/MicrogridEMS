package com.xaarlox.microgrid_ems.domain.repository

import com.xaarlox.microgrid_ems.domain.model.Alarm
import com.xaarlox.microgrid_ems.domain.model.EnergySource
import com.xaarlox.microgrid_ems.domain.model.ForecastResult
import com.xaarlox.microgrid_ems.domain.model.MicrogridSettings
import com.xaarlox.microgrid_ems.domain.model.MicrogridSnapshot
import kotlinx.coroutines.flow.Flow

/*
 * Repository contracts of the domain layer.
 * ViewModels depend only on these interfaces, which allows replacing
 * implementations with fakes in unit tests (dependency inversion principle)
 */

interface SourceRepository {
    fun observeSources(): Flow<List<EnergySource>>
    suspend fun getSource(id: Long): EnergySource?
    suspend fun save(source: EnergySource): Long
    suspend fun delete(id: Long)
    suspend fun setActive(id: Long, active: Boolean)
    suspend fun seedDefaultsIfEmpty()
}

interface ReadingRepository {
    suspend fun save(snapshot: MicrogridSnapshot)
    suspend fun getLatest(): MicrogridSnapshot?
    suspend fun getRecent(limit: Int): List<MicrogridSnapshot>

    /** Readings within the last [windowMillis] ms of simulated time (relative to the newest record) */
    fun observeWindow(windowMillis: Long): Flow<List<MicrogridSnapshot>>
    suspend fun deleteOlderThan(timestamp: Long)
    suspend fun clear()
}

interface AlarmRepository {
    fun observeAlarms(): Flow<List<Alarm>>
    fun observeUnacknowledgedCount(): Flow<Int>
    suspend fun add(alarms: List<Alarm>)
    suspend fun acknowledge(id: Long)
    suspend fun acknowledgeAll()
    suspend fun clear()
}

interface SettingsRepository {
    val settings: Flow<MicrogridSettings>
    suspend fun get(): MicrogridSettings
    suspend fun update(settings: MicrogridSettings)
}

interface ForecastRepository {
    /**
     * Returns the weather forecast: from cache if it is fresh, otherwise from the network.
     * On a network error returns [ForecastResult.Failure] with cached data (if any)
     */
    suspend fun getForecast(
        latitude: Double,
        longitude: Double,
        forceRefresh: Boolean
    ): ForecastResult
}

/** Source of the current time (abstraction for testing cache TTL) */
fun interface TimeProvider {
    fun now(): Long
}