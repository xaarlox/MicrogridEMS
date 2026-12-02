package com.xaarlox.microgrid_ems

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.xaarlox.microgrid_ems.data.local.MicrogridDatabase
import com.xaarlox.microgrid_ems.data.local.entity.AlarmEntity
import com.xaarlox.microgrid_ems.data.local.entity.EnergyReadingEntity
import com.xaarlox.microgrid_ems.data.local.entity.ForecastHourEntity
import com.xaarlox.microgrid_ems.data.local.entity.SettingsEntity
import com.xaarlox.microgrid_ems.data.local.entity.SourceEntity
import com.xaarlox.microgrid_ems.data.repository.SourceRepositoryImpl
import com.xaarlox.microgrid_ems.domain.model.SourceType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Room integration tests: a real in-memory SQLite database and real DAO SQL queries
 */
@RunWith(AndroidJUnit4::class)
class MicrogridDatabaseTest {

    private lateinit var db: MicrogridDatabase

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            MicrogridDatabase::class.java
        ).allowMainThreadQueries().build()
    }

    @After
    fun tearDown() = db.close()

    private fun reading(timestamp: Long) = EnergyReadingEntity(
        timestamp = timestamp, intervalMinutes = 60, pvKw = 1.0, windKw = 0.0, loadKw = 2.0,
        batteryKw = 0.0, gridKw = 1.0, curtailedKw = 0.0, unservedKw = 0.0, socPercent = 50.0,
        voltageV = 230.0, frequencyHz = 50.0, gridAvailable = true, irradianceWm2 = 100.0,
        windSpeedMs = 3.0, ambientTempC = 5.0
    )

    @Test
    fun sourceDao_insertUpdateDelete() = runTest {
        val dao = db.sourceDao()
        val id = dao.insert(
            SourceEntity(
                name = "СЕС",
                type = "SOLAR",
                ratedPowerKw = 10.0,
                capacityKwh = 0.0,
                isActive = true,
                createdAt = 1
            )
        )
        assertEquals(1, dao.update(id, "СЕС-2", "SOLAR", 12.0, 0.0, false))
        val stored = dao.getById(id)!!
        assertEquals("СЕС-2", stored.name)
        assertFalse(stored.isActive)

        assertEquals(1, dao.deleteById(id))
        assertNull(dao.getById(id))
        assertEquals(0, dao.update(id, "X", "SOLAR", 1.0, 0.0, true))
    }

    @Test
    fun sourceRepository_seedsDefaultsIntoRealDatabase() = runTest {
        val repository = SourceRepositoryImpl(db.sourceDao()) { 1_000L }
        repository.seedDefaultsIfEmpty()
        val sources = repository.observeSources().first()
        assertEquals(SourceRepositoryImpl.DEFAULT_SOURCES.size, sources.size)
        assertTrue(sources.any { it.type == SourceType.BATTERY })
    }

    @Test
    fun readingDao_observeWindowReturnsOnlyRecentRecords() = runTest {
        val dao = db.readingDao()
        val hour = 3_600_000L
        (0..10).forEach { dao.insert(reading(it * hour)) }

        val window = dao.observeWindow(3 * hour).first()
        assertEquals(listOf(8 * hour, 9 * hour, 10 * hour), window.map { it.timestamp })

        val recent = dao.getRecent(2)
        assertEquals(listOf(9 * hour, 10 * hour), recent.map { it.timestamp })
        assertEquals(10 * hour, dao.getLatest()!!.timestamp)

        assertEquals(5, dao.deleteOlderThan(5 * hour))
    }

    @Test
    fun alarmDao_acknowledgeUpdatesCounter() = runTest {
        val dao = db.alarmDao()
        dao.insertAll(
            listOf(
                AlarmEntity(
                    timestamp = 1,
                    type = "LOW_SOC",
                    severity = "WARNING",
                    message = "a",
                    value = 1.0,
                    acknowledged = false
                ),
                AlarmEntity(
                    timestamp = 2,
                    type = "GRID_LOSS",
                    severity = "WARNING",
                    message = "b",
                    value = 0.0,
                    acknowledged = false
                )
            )
        )
        assertEquals(2, dao.observeUnacknowledgedCount().first())
        val newest = dao.observeAll().first().first()
        assertEquals(2L, newest.timestamp)

        dao.acknowledge(newest.id)
        assertEquals(1, dao.observeUnacknowledgedCount().first())
        dao.acknowledgeAll()
        assertEquals(0, dao.observeUnacknowledgedCount().first())
    }

    @Test
    fun forecastDao_replaceForLocationIsAtomic() = runTest {
        val dao = db.forecastDao()
        fun hour(key: String, time: String, fetchedAt: Long) =
            ForecastHourEntity(key, time, 50.0, 30.0, 0.0, 100.0, 5.0, 50.0, fetchedAt)

        dao.replaceForLocation(
            "a",
            listOf(hour("a", "2026-12-02T00:00", 1), hour("a", "2026-12-02T01:00", 1))
        )
        dao.replaceForLocation("b", listOf(hour("b", "2026-12-02T00:00", 1)))
        dao.replaceForLocation("a", listOf(hour("a", "2026-12-03T00:00", 2)))

        val a = dao.getForLocation("a")
        assertEquals(listOf("2026-12-03T00:00"), a.map { it.time })
        assertEquals(1, dao.getForLocation("b").size)
    }

    @Test
    fun settingsDao_upsertKeepsSingleRow() = runTest {
        val dao = db.settingsDao()
        assertNull(dao.get())
        val settings = SettingsEntity(
            locationName = "Київ",
            latitude = 50.45,
            longitude = 30.52,
            baseLoadKw = 40.0,
            gridLimitKw = 60.0,
            socMinPercent = 10.0,
            socMaxPercent = 95.0,
            lowSocAlarmPercent = 20.0,
            minutesPerTick = 5,
            simulationEnabled = true
        )
        dao.upsert(settings)
        dao.upsert(settings.copy(baseLoadKw = 55.0))
        assertEquals(55.0, dao.get()!!.baseLoadKw, 0.0)
        assertEquals(55.0, dao.observe().first()!!.baseLoadKw, 0.0)
    }
}