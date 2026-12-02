package com.xaarlox.microgrid_ems.domain

import com.xaarlox.microgrid_ems.domain.logic.BatteryState
import com.xaarlox.microgrid_ems.domain.logic.DispatchInput
import com.xaarlox.microgrid_ems.domain.logic.EmsDispatcher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class EmsDispatcherTest {

    private val delta = 1e-6

    private fun input(
        pv: Double = 0.0,
        wind: Double = 0.0,
        load: Double = 0.0,
        soc: Double = 50.0,
        capacity: Double = 100.0,
        maxPower: Double = 40.0,
        gridAvailable: Boolean = true,
        gridLimit: Double = 60.0,
        dt: Double = 1.0
    ) = DispatchInput(
        pvKw = pv,
        windKw = wind,
        loadKw = load,
        battery = BatteryState(capacityKwh = capacity, maxPowerKw = maxPower, socPercent = soc),
        socMinPercent = 10.0,
        socMaxPercent = 95.0,
        gridAvailable = gridAvailable,
        gridLimitKw = gridLimit,
        dtHours = dt
    )

    @Test
    fun `surplus charges battery first`() {
        val r = EmsDispatcher.dispatch(input(pv = 50.0, load = 20.0))
        assertEquals(30.0, r.batteryKw, delta)
        assertEquals(0.0, r.gridKw, delta)
        assertEquals(78.5, r.socPercent, delta)
    }

    @Test
    fun `surplus above battery power is exported`() {
        val r = EmsDispatcher.dispatch(input(pv = 100.0, load = 20.0))
        assertEquals(40.0, r.batteryKw, delta)
        assertEquals(-40.0, r.gridKw, delta)
        assertEquals(0.0, r.curtailedKw, delta)
    }

    @Test
    fun `full battery and grid limit lead to curtailment`() {
        val r = EmsDispatcher.dispatch(input(pv = 120.0, load = 20.0, soc = 95.0))
        assertEquals(0.0, r.batteryKw, delta)
        assertEquals(-60.0, r.gridKw, delta)
        assertEquals(40.0, r.curtailedKw, delta)
    }

    @Test
    fun `islanded surplus without room is curtailed`() {
        val r =
            EmsDispatcher.dispatch(input(pv = 80.0, load = 30.0, soc = 95.0, gridAvailable = false))
        assertEquals(0.0, r.gridKw, delta)
        assertEquals(50.0, r.curtailedKw, delta)
    }

    @Test
    fun `deficit is covered by battery discharge`() {
        val r = EmsDispatcher.dispatch(input(load = 30.0))
        assertEquals(-30.0, r.batteryKw, delta)
        assertEquals(0.0, r.gridKw, delta)
        assertEquals(50.0 - 30.0 / 0.95, r.socPercent, delta)
    }

    @Test
    fun `discharge is limited by energy above minimum soc`() {
        val r = EmsDispatcher.dispatch(input(load = 30.0, soc = 12.0))
        assertEquals(-1.9, r.batteryKw, delta)
        assertEquals(28.1, r.gridKw, delta)
        assertEquals(10.0, r.socPercent, 1e-9)
    }

    @Test
    fun `deficit beyond battery and grid causes load shedding in island`() {
        val r = EmsDispatcher.dispatch(input(load = 70.0, gridAvailable = false, dt = 0.5))
        assertEquals(-40.0, r.batteryKw, delta)
        assertEquals(0.0, r.gridKw, delta)
        assertEquals(30.0, r.unservedKw, delta)
    }

    @Test
    fun `no battery means direct grid exchange`() {
        val r =
            EmsDispatcher.dispatch(input(pv = 10.0, load = 25.0, capacity = 0.0, maxPower = 0.0))
        assertEquals(0.0, r.batteryKw, delta)
        assertEquals(15.0, r.gridKw, delta)
        assertEquals(50.0, r.socPercent, delta)
    }

    @Test
    fun `power balance holds for random inputs`() {
        val random = Random(42)
        repeat(1_000) {
            val i = input(
                pv = random.nextDouble(0.0, 120.0),
                wind = random.nextDouble(0.0, 40.0),
                load = random.nextDouble(0.0, 150.0),
                soc = random.nextDouble(10.0, 95.0),
                gridAvailable = random.nextBoolean(),
                dt = random.nextDouble(0.01, 1.0)
            )
            val r = EmsDispatcher.dispatch(i)
            val supply =
                i.pvKw + i.windKw + r.gridKw.coerceAtLeast(0.0) + (-r.batteryKw).coerceAtLeast(0.0) + r.unservedKw
            val demand =
                i.loadKw + r.batteryKw.coerceAtLeast(0.0) + (-r.gridKw).coerceAtLeast(0.0) + r.curtailedKw
            assertEquals("Баланс порушено для $i", supply, demand, 1e-6)
            assertTrue("SoC ${r.socPercent} поза межами", r.socPercent in 10.0 - 1e-9..95.0 + 1e-9)
            assertTrue(kotlin.math.abs(r.gridKw) <= 60.0 + 1e-9)
        }
    }
}