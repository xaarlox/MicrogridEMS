package com.xaarlox.microgrid_ems

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.xaarlox.microgrid_ems.data.local.MicrogridDatabase
import com.xaarlox.microgrid_ems.data.repository.AlarmRepositoryImpl
import com.xaarlox.microgrid_ems.data.repository.ReadingRepositoryImpl
import com.xaarlox.microgrid_ems.data.repository.SettingsRepositoryImpl
import com.xaarlox.microgrid_ems.data.repository.SourceRepositoryImpl
import com.xaarlox.microgrid_ems.domain.model.AlarmType
import com.xaarlox.microgrid_ems.domain.model.EnergySource
import com.xaarlox.microgrid_ems.domain.model.MicrogridSettings
import com.xaarlox.microgrid_ems.domain.model.SourceType
import com.xaarlox.microgrid_ems.domain.simulation.MicrogridEngine
import com.xaarlox.microgrid_ems.domain.simulation.MicrogridSimulator
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.random.Random

/**
 * Integration test of the full data path on a device: engine → real repositories → real Room SQL.
 * Unlike the JVM tests, nothing here is faked except the time source and the random seed
 */
@RunWith(AndroidJUnit4::class)
class EngineRoomIntegrationTest {

    private lateinit var db: MicrogridDatabase
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private lateinit var sources: SourceRepositoryImpl
    private lateinit var readings: ReadingRepositoryImpl
    private lateinit var alarms: AlarmRepositoryImpl
    private lateinit var settings: SettingsRepositoryImpl

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            MicrogridDatabase::class.java
        ).build()
        sources = SourceRepositoryImpl(db.sourceDao()) { 1_000L }
        readings = ReadingRepositoryImpl(db.readingDao())
        alarms = AlarmRepositoryImpl(db.alarmDao())
        settings = SettingsRepositoryImpl(db.settingsDao())
    }

    @After
    fun tearDown() {
        scope.cancel()
        db.close()
    }

    private fun engine() = MicrogridEngine(
        scope = scope,
        sourceRepository = sources,
        settingsRepository = settings,
        readingRepository = readings,
        alarmRepository = alarms,
        timeProvider = { 1_780_000_000_000L },
        simulator = MicrogridSimulator(Random(3)),
        tickMillis = 5L
    )

    private fun waitUntil(timeoutMs: Long = 10_000, condition: suspend () -> Boolean) =
        runBlocking {
            withTimeout(timeoutMs) { while (!condition()) delay(10) }
        }

    @Test
    fun readingsArePersistedInOrderAndQueryableByWindow() = runBlocking {
        settings.update(MicrogridSettings(minutesPerTick = 10))
        sources.save(EnergySource(0, "СЕС", SourceType.SOLAR, 40.0))
        val engine = engine()
        engine.start()
        waitUntil { readings.getRecent(100).size >= 12 }
        engine.stop()

        val stored = readings.getRecent(100)
        stored.zipWithNext()
            .forEach { (a, b) -> assertEquals(10 * 60_000L, b.timestamp - a.timestamp) }
        // The last hour of simulated time = 6 readings of 10 minutes
        val window = readings.observeWindow(60 * 60_000L).first()
        assertEquals(6, window.size)
    }

    @Test
    fun gridOutageWithoutBattery_createsAlarmsOnce_andTheyCanBeAcknowledged() = runBlocking {
        sources.save(EnergySource(0, "СЕС", SourceType.SOLAR, 10.0))
        val engine = engine()
        engine.updateFaults { it.copy(gridOutage = true, peakLoad = true) }
        engine.start()
        waitUntil { alarms.observeAlarms().first().any { it.type == AlarmType.LOAD_SHEDDING } }
        waitUntil { readings.getRecent(1000).size >= 20 }
        engine.stop()

        val log = alarms.observeAlarms().first()
        // Rising-edge detection: a continuous outage is logged once, not on every step
        assertEquals(1, log.count { it.type == AlarmType.GRID_LOSS })
        assertTrue(alarms.observeUnacknowledgedCount().first() > 0)

        alarms.acknowledgeAll()
        assertEquals(0, alarms.observeUnacknowledgedCount().first())
    }

    @Test
    fun engineResumesFromDatabaseAfterRestart() = runBlocking {
        sources.save(EnergySource(0, "BESS", SourceType.BATTERY, 20.0, capacityKwh = 50.0))
        val first = engine()
        first.start()
        waitUntil { readings.getRecent(10).size >= 3 }
        first.stop()
        val last = readings.getLatest()!!

        val second = engine()
        second.start()
        waitUntil { readings.getLatest()!!.timestamp > last.timestamp }
        second.stop()

        val next = readings.getRecent(1000).first { it.timestamp > last.timestamp }
        assertEquals(last.timestamp + last.intervalMinutes * 60_000L, next.timestamp)
    }
}