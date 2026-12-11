package com.xaarlox.microgrid_ems.domain.edge

import com.xaarlox.microgrid_ems.domain.logic.AlarmDetector
import com.xaarlox.microgrid_ems.domain.logic.AlarmThresholds
import com.xaarlox.microgrid_ems.domain.model.AlarmSeverity
import com.xaarlox.microgrid_ems.domain.model.AlarmType
import com.xaarlox.microgrid_ems.domain.model.MicrogridSnapshot
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized

/**
 * Voltage and frequency limits of DSTU EN 50160 checked exactly at the boundaries:
 * a value equal to the limit is still allowed, the next value above it is not
 */
@RunWith(Parameterized::class)
class AlarmThresholdBoundaryTest(
    private val case: String,
    private val voltage: Double,
    private val frequency: Double,
    private val expected: Set<Pair<AlarmType, AlarmSeverity>>
) {
    companion object {
        private val V = AlarmType.VOLTAGE_DEVIATION
        private val F = AlarmType.FREQUENCY_DEVIATION

        @JvmStatic
        @Parameterized.Parameters(name = "{0}")
        fun cases(): List<Array<Any>> = listOf(
            arrayOf("nominal", 230.0, 50.0, emptySet<Pair<AlarmType, AlarmSeverity>>()),
            arrayOf("+5 % exactly", 241.5, 50.0, emptySet<Pair<AlarmType, AlarmSeverity>>()),
            arrayOf("+5.1 %", 241.8, 50.0, setOf(V to AlarmSeverity.WARNING)),
            arrayOf("-10 % exactly", 207.0, 50.0, setOf(V to AlarmSeverity.WARNING)),
            arrayOf("-10.1 %", 206.7, 50.0, setOf(V to AlarmSeverity.CRITICAL)),
            arrayOf("+10.1 %", 253.3, 50.0, setOf(V to AlarmSeverity.CRITICAL)),
            arrayOf("49.5 Hz exactly", 230.0, 49.5, emptySet<Pair<AlarmType, AlarmSeverity>>()),
            arrayOf("49.49 Hz", 230.0, 49.49, setOf(F to AlarmSeverity.WARNING)),
            arrayOf("52 Hz exactly", 230.0, 52.0, setOf(F to AlarmSeverity.WARNING)),
            arrayOf("52.01 Hz", 230.0, 52.01, setOf(F to AlarmSeverity.CRITICAL)),
            arrayOf(
                "both critical",
                180.0,
                47.0,
                setOf(V to AlarmSeverity.CRITICAL, F to AlarmSeverity.CRITICAL)
            )
        )
    }

    @Test
    fun evaluate() {
        val snapshot = MicrogridSnapshot(
            timestamp = 0,
            intervalMinutes = 5,
            pvKw = 10.0,
            windKw = 0.0,
            loadKw = 10.0,
            batteryKw = 0.0,
            gridKw = 0.0,
            curtailedKw = 0.0,
            unservedKw = 0.0,
            socPercent = 60.0,
            voltageV = voltage,
            frequencyHz = frequency,
            gridAvailable = true,
            irradianceWm2 = 500.0,
            windSpeedMs = 5.0,
            ambientTempC = 10.0
        )
        val found = AlarmDetector(AlarmThresholds()).evaluate(snapshot, hasBattery = true)
            .map { it.key }
            .filter { it.first == V || it.first == F }
            .toSet()
        assertEquals(case, expected, found)
    }
}