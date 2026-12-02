package com.xaarlox.microgrid_ems.domain

import com.xaarlox.microgrid_ems.domain.logic.AlarmDetector
import com.xaarlox.microgrid_ems.domain.logic.AlarmThresholds
import com.xaarlox.microgrid_ems.domain.model.AlarmSeverity
import com.xaarlox.microgrid_ems.domain.model.AlarmType
import com.xaarlox.microgrid_ems.testutil.snapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmDetectorTest {

    private val detector = AlarmDetector(
        AlarmThresholds(
            lowSocPercent = 20.0,
            socMinPercent = 10.0,
            gridLimitKw = 60.0
        )
    )

    @Test
    fun `normal state raises no alarms`() {
        assertTrue(
            detector.evaluate(snapshot(socPercent = 60.0, gridKw = 10.0), hasBattery = true)
                .isEmpty()
        )
    }

    @Test
    fun `low soc raises warning`() {
        val alarms = detector.evaluate(snapshot(socPercent = 15.0), hasBattery = true)
        assertEquals(listOf(AlarmType.LOW_SOC to AlarmSeverity.WARNING), alarms.map { it.key })
    }

    @Test
    fun `soc at minimum raises critical alarm instead of warning`() {
        val alarms = detector.evaluate(snapshot(socPercent = 10.2), hasBattery = true)
        assertEquals(listOf(AlarmType.CRITICAL_SOC), alarms.map { it.type })
        assertEquals(AlarmSeverity.CRITICAL, alarms.single().severity)
    }

    @Test
    fun `soc alarms ignored without battery`() {
        assertTrue(detector.evaluate(snapshot(socPercent = 5.0), hasBattery = false).isEmpty())
    }

    @Test
    fun `islanding with deficit raises grid loss and load shedding`() {
        val alarms = detector.evaluate(
            snapshot(gridAvailable = false, unservedKw = 12.0, socPercent = 60.0),
            hasBattery = true
        )
        val types = alarms.map { it.type }.toSet()
        assertTrue(AlarmType.GRID_LOSS in types)
        assertTrue(AlarmType.LOAD_SHEDDING in types)
    }

    @Test
    fun `grid limit reached raises warning`() {
        val alarms = detector.evaluate(snapshot(gridKw = 60.0), hasBattery = false)
        assertEquals(listOf(AlarmType.GRID_LIMIT), alarms.map { it.type })
    }

    @Test
    fun `voltage deviation thresholds follow EN 50160`() {
        assertTrue(
            detector.evaluate(snapshot(voltageV = 240.0), false).isEmpty()
        )
        assertEquals(
            AlarmSeverity.WARNING,
            detector.evaluate(snapshot(voltageV = 245.0), false)
                .single().severity
        )
        assertEquals(
            AlarmSeverity.CRITICAL,
            detector.evaluate(snapshot(voltageV = 200.0), false)
                .single().severity
        )
    }

    @Test
    fun `frequency deviation thresholds`() {
        assertTrue(detector.evaluate(snapshot(frequencyHz = 50.3), false).isEmpty())
        assertEquals(
            AlarmSeverity.WARNING,
            detector.evaluate(snapshot(frequencyHz = 49.2), false).single().severity
        )
        assertEquals(
            AlarmSeverity.CRITICAL,
            detector.evaluate(snapshot(frequencyHz = 47.5), false).single().severity
        )
    }

    @Test
    fun `curtailment is informational`() {
        val alarm = detector.evaluate(snapshot(curtailedKw = 5.0), false).single()
        assertEquals(AlarmType.CURTAILMENT, alarm.type)
        assertEquals(AlarmSeverity.INFO, alarm.severity)
    }

    @Test
    fun `only rising edge alarms are reported`() {
        val first = detector.evaluate(snapshot(socPercent = 15.0, curtailedKw = 2.0), true)
        val fresh1 = AlarmDetector.newAlarms(first, emptySet())
        assertEquals(2, fresh1.size)

        // Same conditions on the next step — no new events
        val second = detector.evaluate(snapshot(socPercent = 14.0, curtailedKw = 3.0), true)
        assertTrue(AlarmDetector.newAlarms(second, first.map { it.key }.toSet()).isEmpty())

        // Escalation to critical level — a new event
        val third = detector.evaluate(snapshot(socPercent = 10.0), true)
        assertEquals(
            listOf(AlarmType.CRITICAL_SOC),
            AlarmDetector.newAlarms(third, second.map { it.key }.toSet()).map { it.type })
    }
}