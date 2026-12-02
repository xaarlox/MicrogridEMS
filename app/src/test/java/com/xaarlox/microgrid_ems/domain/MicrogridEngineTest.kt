package com.xaarlox.microgrid_ems.domain

import com.xaarlox.microgrid_ems.domain.model.AlarmType
import com.xaarlox.microgrid_ems.domain.model.EnergySource
import com.xaarlox.microgrid_ems.domain.model.MicrogridSettings
import com.xaarlox.microgrid_ems.domain.model.SourceType
import com.xaarlox.microgrid_ems.domain.simulation.MicrogridEngine
import com.xaarlox.microgrid_ems.domain.simulation.MicrogridSimulator
import com.xaarlox.microgrid_ems.testutil.FakeAlarmRepository
import com.xaarlox.microgrid_ems.testutil.FakeReadingRepository
import com.xaarlox.microgrid_ems.testutil.FakeSettingsRepository
import com.xaarlox.microgrid_ems.testutil.FakeSourceRepository
import com.xaarlox.microgrid_ems.testutil.snapshot
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

/**
 * Engine integration test: simulation → history persistence → alarm log.
 * Runs in real time with a 1 ms tick
 */
class MicrogridEngineTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val readings = FakeReadingRepository()
    private val alarms = FakeAlarmRepository()
    private val settings = FakeSettingsRepository(MicrogridSettings(minutesPerTick = 10))
    private val sources = FakeSourceRepository(
        listOf(EnergySource(1, "СЕС", SourceType.SOLAR, 30.0))   // no BESS
    )

    private fun engine(start: Long = 0L) = MicrogridEngine(
        scope = scope,
        sourceRepository = sources,
        settingsRepository = settings,
        readingRepository = readings,
        alarmRepository = alarms,
        timeProvider = { start },
        simulator = MicrogridSimulator(Random(1)),
        tickMillis = 1L
    )

    @After
    fun tearDown() = scope.cancel()

    private fun waitUntil(condition: () -> Boolean) = runBlocking {
        withTimeout(5_000) { while (!condition()) delay(5) }
    }

    @Test
    fun `engine persists consecutive readings`() {
        val engine = engine()
        engine.start()
        waitUntil { readings.readings.value.size >= 5 }
        engine.stop()

        val stored = readings.readings.value
        stored.zipWithNext()
            .forEach { (a, b) -> assertEquals(10 * 60_000L, b.timestamp - a.timestamp) }
        assertEquals(30.0, engine.capacity.value.solarKw, 0.0)
        assertTrue(engine.history.value.isNotEmpty())
    }

    @Test
    fun `engine resumes from last stored reading`() = runBlocking {
        readings.save(snapshot(timestamp = 1_000_000L, intervalMinutes = 10, socPercent = 33.0))
        val engine = engine()
        engine.start()
        waitUntil { readings.readings.value.size >= 2 }
        engine.stop()

        assertEquals(1_000_000L + 10 * 60_000L, readings.readings.value[1].timestamp)
    }

    @Test
    fun `grid outage without battery creates alarms once`() {
        val engine = engine()
        engine.updateFaults { it.copy(gridOutage = true) }
        engine.start()
        waitUntil { readings.readings.value.size >= 20 }
        engine.stop()

        val gridLossAlarms = alarms.alarms.value.filter { it.type == AlarmType.GRID_LOSS }
        assertEquals("Тривога має реєструватися лише на фронті події", 1, gridLossAlarms.size)
    }

    @Test
    fun `disabled simulation produces no readings`() = runBlocking {
        settings.update(settings.get().copy(simulationEnabled = false))
        val engine = engine()
        engine.start()
        delay(100)
        engine.stop()
        assertTrue(readings.readings.value.isEmpty())
    }
}