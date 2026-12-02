package com.xaarlox.microgrid_ems.domain

import com.xaarlox.microgrid_ems.domain.model.FaultState
import com.xaarlox.microgrid_ems.domain.model.InstalledCapacity
import com.xaarlox.microgrid_ems.domain.model.MicrogridSettings
import com.xaarlox.microgrid_ems.domain.simulation.MicrogridSimulator
import com.xaarlox.microgrid_ems.domain.simulation.SimulationConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import kotlin.random.Random

class MicrogridSimulatorTest {

    private val capacity = InstalledCapacity(
        solarKw = 80.0,
        windKw = 25.0,
        batteryPowerKw = 40.0,
        batteryCapacityKwh = 120.0
    )
    private val settings = MicrogridSettings(minutesPerTick = 15)

    private fun startOf(month: Int, day: Int, hour: Int): Long = Calendar.getInstance().apply {
        set(2026, month, day, hour, 0, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun run(
        faults: FaultState = FaultState(),
        steps: Int = 300,
        seed: Int = 7,
        start: Long = startOf(Calendar.JUNE, 15, 0)
    ) =
        MicrogridSimulator(Random(seed)).let { sim ->
            var soc = 60.0
            var t = start
            List(steps) {
                sim.step(t, SimulationConfig(settings, capacity, faults), soc).also {
                    soc = it.socPercent
                    t += settings.minutesPerTick * 60_000L
                }
            }
        }

    @Test
    fun `power balance holds on every step`() {
        run().forEach { s ->
            val supply = s.pvKw + s.windKw + s.importKw + s.dischargeKw + s.unservedKw
            val demand = s.loadKw + s.chargeKw + s.exportKw + s.curtailedKw
            assertEquals(supply, demand, 1e-6)
            assertTrue(s.socPercent in settings.socMinPercent - 1e-9..settings.socMaxPercent + 1e-9)
        }
    }

    @Test
    fun `no solar generation at night`() {
        val night = run(steps = 4, start = startOf(Calendar.DECEMBER, 2, 1))
        assertTrue(night.all { it.pvKw == 0.0 })
    }

    @Test
    fun `grid outage switches to island mode`() {
        val island = run(FaultState(gridOutage = true))
        assertTrue(island.all { !it.gridAvailable && it.gridKw == 0.0 })
    }

    @Test
    fun `same seed gives reproducible results`() {
        assertEquals(run(seed = 3, steps = 50), run(seed = 3, steps = 50))
    }

    @Test
    fun `wind calm stops wind turbines`() {
        assertTrue(run(FaultState(windCalm = true), steps = 50).all { it.windKw == 0.0 })
    }
}