package com.xaarlox.microgrid_ems.data.repository

import com.xaarlox.microgrid_ems.data.local.dao.AlarmDao
import com.xaarlox.microgrid_ems.data.local.dao.ReadingDao
import com.xaarlox.microgrid_ems.data.local.dao.SettingsDao
import com.xaarlox.microgrid_ems.data.local.dao.SourceDao
import com.xaarlox.microgrid_ems.data.local.toDomain
import com.xaarlox.microgrid_ems.data.local.toEntity
import com.xaarlox.microgrid_ems.domain.model.Alarm
import com.xaarlox.microgrid_ems.domain.model.EnergySource
import com.xaarlox.microgrid_ems.domain.model.MicrogridSettings
import com.xaarlox.microgrid_ems.domain.model.MicrogridSnapshot
import com.xaarlox.microgrid_ems.domain.model.SourceType
import com.xaarlox.microgrid_ems.domain.repository.AlarmRepository
import com.xaarlox.microgrid_ems.domain.repository.ReadingRepository
import com.xaarlox.microgrid_ems.domain.repository.SettingsRepository
import com.xaarlox.microgrid_ems.domain.repository.SourceRepository
import com.xaarlox.microgrid_ems.domain.repository.TimeProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Energy asset registry backed by Room */
class SourceRepositoryImpl(
    private val dao: SourceDao,
    private val timeProvider: TimeProvider
) : SourceRepository {

    override fun observeSources(): Flow<List<EnergySource>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun getSource(id: Long): EnergySource? = dao.getById(id)?.toDomain()

    /** A new asset (id = 0) is inserted with the current creation time; an existing one is updated */
    override suspend fun save(source: EnergySource): Long {
        return if (source.id == 0L) {
            dao.insert(source.copy(createdAt = timeProvider.now()).toEntity())
        } else {
            val updated = dao.update(
                id = source.id,
                name = source.name,
                type = source.type.name,
                ratedPowerKw = source.ratedPowerKw,
                capacityKwh = source.capacityKwh,
                isActive = source.isActive
            )
            check(updated > 0) { "Об'єкт з id=${source.id} не знайдено" }
            source.id
        }
    }

    override suspend fun delete(id: Long) {
        dao.deleteById(id)
    }

    override suspend fun setActive(id: Long, active: Boolean) {
        dao.setActive(id, active)
    }

    /** Seeds the registry with a demo microgrid configuration */
    override suspend fun seedDefaultsIfEmpty() {
        if (dao.count() > 0) return
        val now = timeProvider.now()
        dao.insertAll(
            DEFAULT_SOURCES.mapIndexed { index, source ->
                source.copy(createdAt = now + index).toEntity()
            }
        )
    }

    companion object {
        val DEFAULT_SOURCES = listOf(
            EnergySource(
                name = "СЕС на даху корпусу №1",
                type = SourceType.SOLAR,
                ratedPowerKw = 50.0
            ),
            EnergySource(
                name = "СЕС навісу паркінгу",
                type = SourceType.SOLAR,
                ratedPowerKw = 30.0
            ),
            EnergySource(name = "ВЕУ-1 (вісь 30 м)", type = SourceType.WIND, ratedPowerKw = 25.0),
            EnergySource(
                name = "BESS Li-ion LFP",
                type = SourceType.BATTERY,
                ratedPowerKw = 40.0,
                capacityKwh = 120.0
            )
        )
    }
}

class ReadingRepositoryImpl(private val dao: ReadingDao) : ReadingRepository {

    override suspend fun save(snapshot: MicrogridSnapshot) {
        dao.insert(snapshot.toEntity())
    }

    override suspend fun getLatest(): MicrogridSnapshot? = dao.getLatest()?.toDomain()

    override suspend fun getRecent(limit: Int): List<MicrogridSnapshot> =
        dao.getRecent(limit).map { it.toDomain() }

    override fun observeWindow(windowMillis: Long): Flow<List<MicrogridSnapshot>> =
        dao.observeWindow(windowMillis).map { list -> list.map { it.toDomain() } }

    override suspend fun deleteOlderThan(timestamp: Long) {
        dao.deleteOlderThan(timestamp)
    }

    override suspend fun clear() = dao.deleteAll()
}

class AlarmRepositoryImpl(private val dao: AlarmDao) : AlarmRepository {

    override fun observeAlarms(): Flow<List<Alarm>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    override fun observeUnacknowledgedCount(): Flow<Int> = dao.observeUnacknowledgedCount()

    override suspend fun add(alarms: List<Alarm>) {
        if (alarms.isNotEmpty()) dao.insertAll(alarms.map { it.copy(id = 0).toEntity() })
    }

    override suspend fun acknowledge(id: Long) = dao.acknowledge(id)

    override suspend fun acknowledgeAll() = dao.acknowledgeAll()

    override suspend fun clear() = dao.deleteAll()
}

/**
 * Settings are stored in Room (a single row). If the row does not exist yet,
 * default values are returned
 */
class SettingsRepositoryImpl(private val dao: SettingsDao) : SettingsRepository {

    override val settings: Flow<MicrogridSettings> =
        dao.observe()
            .map { it?.toDomain() ?: MicrogridSettings() }
            .distinctUntilChanged()

    override suspend fun get(): MicrogridSettings = dao.get()?.toDomain() ?: MicrogridSettings()

    override suspend fun update(settings: MicrogridSettings) {
        dao.upsert(settings.toEntity())
    }
}