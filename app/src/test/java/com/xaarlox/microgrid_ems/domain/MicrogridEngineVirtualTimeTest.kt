package com.xaarlox.microgrid_ems.domain

import com.xaarlox.microgrid_ems.domain.model.AlarmType
import com.xaarlox.microgrid_ems.domain.model.EnergySource
import com.xaarlox.microgrid_ems.domain.model.MicrogridSettings
import com.xaarlox.microgrid_ems.domain.model.MicrogridSnapshot
import com.xaarlox.microgrid_ems.domain.model.SourceType
import com.xaarlox.microgrid_ems.domain.repository.ReadingRepository
import com.xaarlox.microgrid_ems.domain.simulation.MicrogridEngine
import com.xaarlox.microgrid_ems.domain.simulation.MicrogridSimulator
import com.xaarlox.microgrid_ems.testutil.FakeAlarmRepository
import com.xaarlox.microgrid_ems.testutil.FakeReadingRepository
import com.xaarlox.microgrid_ems.testutil.FakeSettingsRepository
import com.xaarlox.microgrid_ems.testutil.FakeSourceRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import kotlin.random.Random

/**
 * Asynchronous behaviour of the monitoring engine checked in VIRTUAL time (kotlinx-coroutines-test):
 * `advanceTimeBy` moves the test scheduler instead of waiting, so "10 seconds of monitoring" or
 * "1000 ticks" run in milliseconds and the result is fully deterministic (no flaky sleeps).
 * The existing MicrogridEngineTest covers the same engine in real time.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class MicrogridEngineVirtualTimeTest {

    /** Reading repository that can simulate a full disk and counts retention clean-ups */
    private class FlakyReadingRepository : ReadingRepository {
        private val delegate = FakeReadingRepository()
        val saved: List<MicrogridSnapshot> get() = delegate.readings.value
        var failSaves = false
        var deleteCalls = 0

        override suspend fun save(snapshot: MicrogridSnapshot) {
            if (failSaves) throw IOException("disk full")
            delegate.save(snapshot)
        }

        override suspend fun getLatest() = delegate.getLatest()
        override suspend fun getRecent(limit: Int) = delegate.getRecent(limit)
        override fun observeWindow(windowMillis: Long): Flow<List<MicrogridSnapshot>> =
            delegate.observeWindow(windowMillis)

        override suspend fun deleteOlderThan(timestamp: Long) {
            deleteCalls++
            delegate.deleteOlderThan(timestamp)
        }

        override suspend fun clear() = delegate.clear()
    }

    private val readings = FlakyReadingRepository()
    private val alarms = FakeAlarmRepository()
    private val settings = FakeSettingsRepository(MicrogridSettings(minutesPerTick = 5))
    private val sources = FakeSourceRepository(
        listOf(
            EnergySource(1, "СЕС", SourceType.SOLAR, 30.0),
            EnergySource(2, "BESS", SourceType.BATTERY, 20.0, capacityKwh = 50.0)
        )
    )

    /** The engine runs in backgroundScope: it is cancelled automatically when the test ends */
    private fun TestScope.engine(tickMillis: Long = 1_000L) = MicrogridEngine(
        scope = backgroundScope,
        sourceRepository = sources,
        settingsRepository = settings,
        readingRepository = readings,
        alarmRepository = alarms,
        timeProvider = { 1_780_000_000_000L },
        simulator = MicrogridSimulator(Random(7)),
        tickMillis = tickMillis
    )

    @Test
    fun `exactly one simulation step per tick of virtual time`() = runTest {
        val engine = engine()
        engine.start()
        runCurrent()
        assertEquals(1, readings.saved.size) // the first step happens immediately

        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(11, readings.saved.size)
        readings.saved.zipWithNext()
            .forEach { (a, b) -> assertEquals(5 * 60_000L, b.timestamp - a.timestamp) }
        assertEquals(readings.saved.last(), engine.latest.value)
    }

    @Test
    fun `fault scenario is applied from the next step and alarm is logged`() = runTest {
        val engine = engine()
        engine.start()
        runCurrent()
        assertTrue(engine.latest.value!!.gridAvailable)

        engine.updateFaults { it.copy(gridOutage = true) }
        advanceTimeBy(1_000)
        runCurrent()

        assertFalse(engine.latest.value!!.gridAvailable)
        assertEquals(1, alarms.alarms.value.count { it.type == AlarmType.GRID_LOSS })
    }

    @Test
    fun `storage failure is reported but monitoring continues, then recovers`() = runTest {
        val engine = engine()
        engine.start()
        runCurrent()
        val before = readings.saved.size

        readings.failSaves = true
        advanceTimeBy(3_000)
        runCurrent()
        assertNotNull(engine.lastError.value)
        assertTrue(engine.lastError.value!!.contains("disk full"))
        assertEquals(before, readings.saved.size)
        // The live state keeps updating even though nothing is written
        assertEquals(engine.history.value.last(), engine.latest.value)
        assertEquals(before + 3, engine.history.value.size)

        readings.failSaves = false
        advanceTimeBy(1_000)
        runCurrent()
        assertNull(engine.lastError.value)
        assertEquals(before + 1, readings.saved.size)
    }

    @Test
    fun `stop cancels the loop and start resumes from the stored state`() = runTest {
        val engine = engine()
        engine.start()
        advanceTimeBy(3_000)
        runCurrent()
        assertEquals(4, readings.saved.size)

        engine.stop()
        advanceTimeBy(10_000)
        runCurrent()
        assertEquals(4, readings.saved.size)

        engine.start()
        runCurrent()
        assertEquals(5, readings.saved.size)
        val (previous, resumed) = readings.saved.takeLast(2)
        assertEquals(previous.timestamp + 5 * 60_000L, resumed.timestamp)
    }

    @Test
    fun `starting twice does not create a second loop`() = runTest {
        val engine = engine()
        engine.start()
        engine.start()
        advanceTimeBy(2_000)
        runCurrent()
        assertEquals(3, readings.saved.size)
    }

    @Test
    fun `old history is cleaned up every 1000 ticks`() = runTest {
        val engine = engine(tickMillis = 1L)
        engine.start()
        // Ticks happen at t = 0, 1, 2 … ms; advanceTimeBy(999) runs the ticks at 0…998 = 999 steps
        advanceTimeBy(999)
        assertEquals(0, readings.deleteCalls)
        runCurrent() // tick at t = 999 is the 1000th step
        assertEquals(1, readings.deleteCalls)
    }

    @Test
    fun `settings change is picked up reactively without restart`() = runTest {
        settings.state.value = MicrogridSettings(minutesPerTick = 5, simulationEnabled = false)
        val engine = engine()
        engine.start()
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals(0, readings.saved.size)

        settings.state.value = MicrogridSettings(minutesPerTick = 15, simulationEnabled = true)
        advanceTimeBy(2_000)
        runCurrent()
        assertTrue(readings.saved.size >= 2)
        val steps = readings.saved.zipWithNext().map { (a, b) -> b.timestamp - a.timestamp }
        assertTrue(steps.all { it == 15 * 60_000L })
    }

    @Test
    fun `removing the battery from the registry changes installed capacity on the fly`() = runTest {
        val engine = engine()
        engine.start()
        runCurrent()
        assertTrue(engine.capacity.value.hasBattery)

        sources.sources.value = sources.sources.value.filter { it.type != SourceType.BATTERY }
        advanceTimeBy(1_000)
        runCurrent()
        assertFalse(engine.capacity.value.hasBattery)
        assertEquals(0.0, engine.latest.value!!.batteryKw, 0.0)
    }
}