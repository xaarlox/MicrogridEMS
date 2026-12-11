package com.xaarlox.microgrid_ems.domain.edge

import com.xaarlox.microgrid_ems.domain.logic.AlarmDetector
import com.xaarlox.microgrid_ems.domain.logic.AlarmThresholds
import com.xaarlox.microgrid_ems.domain.logic.EnergyAnalytics
import com.xaarlox.microgrid_ems.domain.model.AlarmType
import com.xaarlox.microgrid_ems.domain.model.FaultState
import com.xaarlox.microgrid_ems.domain.model.InstalledCapacity
import com.xaarlox.microgrid_ems.domain.model.MicrogridSettings
import com.xaarlox.microgrid_ems.domain.model.MicrogridSnapshot
import com.xaarlox.microgrid_ems.domain.simulation.MicrogridSimulator
import com.xaarlox.microgrid_ems.domain.simulation.SimulationConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import kotlin.random.Random

/**
 * Stress test of the whole simulation chain (weather → generation → load → EMS → power quality):
 * 30 simulated days with a 5-minute step = 8 640 steps for EACH of the 16 combinations of fault scenarios.
 * Checks that nothing degenerates over a long run (NaN, SoC drift outside limits, broken balance)
 */
@RunWith(Parameterized::class)
class SimulationLongRunTest(private val faults: FaultState) {

    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun combinations(): List<FaultState> = (0 until 16).map { bits ->
            FaultState(
                gridOutage = bits and 1 != 0,
                peakLoad = bits and 2 != 0,
                heavyClouds = bits and 4 != 0,
                windCalm = bits and 8 != 0
            )
        }

        private const val STEPS = 30 * 24 * 12
    }

    private val settings = MicrogridSettings(minutesPerTick = 5)
    private val capacity = InstalledCapacity(
        solarKw = 60.0,
        windKw = 20.0,
        batteryPowerKw = 40.0,
        batteryCapacityKwh = 100.0
    )

    private fun run(): List<MicrogridSnapshot> {
        val simulator = MicrogridSimulator(Random(faults.hashCode()))
        val config = SimulationConfig(settings, capacity, faults)
        var t = 1_780_000_000_000L // a day in June 2026
        var soc = 60.0
        return List(STEPS) {
            simulator.step(t, config, soc).also {
                soc = it.socPercent
                t += 5 * 60_000L
            }
        }
    }

    @Test
    fun longRunKeepsPhysicalInvariants() {
        val history = run()
        history.forEach { s ->
            val values = listOf(
                s.pvKw,
                s.windKw,
                s.loadKw,
                s.batteryKw,
                s.gridKw,
                s.socPercent,
                s.voltageV,
                s.frequencyHz
            )
            assertTrue("NaN/Infinity in $s", values.all { it.isFinite() })
            assertTrue(
                "SoC ${s.socPercent}",
                s.socPercent in settings.socMinPercent - 1e-6..settings.socMaxPercent + 1e-6
            )
            assertTrue(s.pvKw in 0.0..capacity.solarKw + 1e-6)
            assertTrue(s.windKw in 0.0..capacity.windKw + 1e-6)
            val balance = s.pvKw + s.windKw + s.importKw + s.dischargeKw + s.unservedKw -
                    (s.loadKw + s.chargeKw + s.exportKw + s.curtailedKw)
            assertEquals(0.0, balance, 1e-6)
            if (faults.gridOutage) assertEquals(0.0, s.gridKw, 0.0)
            if (faults.windCalm) assertTrue(s.windKw <= 1e-9) // 1.5 m/s is below the 3 m/s cut-in speed
        }
    }

    @Test
    fun analyticsIntegratesTheSameEnergyAsTheSteps() {
        val history = run()
        val summary = EnergyAnalytics.summarize(history)
        val stepHours = 5.0 / 60
        assertEquals(
            history.sumOf { it.loadKw * stepHours },
            summary.loadKwh,
            1e-3 * summary.loadKwh
        )
        assertEquals(
            history.sumOf { it.pvKw * stepHours },
            summary.pvKwh,
            1e-3 * maxOf(1.0, summary.pvKwh)
        )
        assertTrue(summary.selfSufficiencyPercent in 0.0..100.0)
    }

    @Test
    fun islandModeWithPeakLoadEventuallyShedsLoad_andAlarmsFire() {
        if (!(faults.gridOutage && faults.peakLoad && faults.heavyClouds && faults.windCalm)) return
        val history = run()
        val detector = AlarmDetector(AlarmThresholds())
        val types =
            history.flatMap { detector.evaluate(it, hasBattery = true) }.map { it.type }.toSet()
        assertTrue(AlarmType.GRID_LOSS in types)
        assertTrue(AlarmType.LOAD_SHEDDING in types)
        assertTrue(AlarmType.CRITICAL_SOC in types)
    }
}