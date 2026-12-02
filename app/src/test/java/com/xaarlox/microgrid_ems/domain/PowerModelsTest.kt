package com.xaarlox.microgrid_ems.domain

import com.xaarlox.microgrid_ems.domain.logic.PowerModels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PowerModelsTest {

    @Test
    fun `pv produces nothing without irradiance`() {
        assertEquals(0.0, PowerModels.pvPowerKw(50.0, 0.0, 20.0), 0.0)
    }

    @Test
    fun `pv power is derated by cell temperature`() {
        assertEquals(43.75, PowerModels.pvPowerKw(50.0, 1000.0, 25.0), 1e-9)
    }

    @Test
    fun `pv works better in cold weather`() {
        val cold = PowerModels.pvPowerKw(50.0, 600.0, -10.0)
        val hot = PowerModels.pvPowerKw(50.0, 600.0, 35.0)
        assertTrue(cold > hot)
    }

    @Test
    fun `wind power curve regions`() {
        assertEquals(0.0, PowerModels.windPowerKw(25.0, 2.0), 0.0)        // below cut-in
        assertEquals(25.0, PowerModels.windPowerKw(25.0, 15.0), 0.0)      // rated region
        assertEquals(0.0, PowerModels.windPowerKw(25.0, 26.0), 0.0)       // cut-out
        val mid = PowerModels.windPowerKw(25.0, 8.0)
        assertTrue(mid > 0.0 && mid < 25.0)
    }

    @Test
    fun `wind power grows monotonically between cut-in and rated speed`() {
        var previous = -1.0
        var v = PowerModels.WIND_CUT_IN
        while (v <= PowerModels.WIND_RATED) {
            val p = PowerModels.windPowerKw(10.0, v)
            assertTrue(p >= previous)
            previous = p
            v += 0.5
        }
    }

    @Test
    fun `wind is stronger at hub height`() {
        val hub = PowerModels.windSpeedAtHub(5.0)
        assertEquals(5.0 * 1.1700, hub, 0.01)
    }

    @Test
    fun `clear sky irradiance follows day and season`() {
        assertEquals(0.0, PowerModels.clearSkyIrradiance(0.0, 172), 0.0)
        val summerNoon = PowerModels.clearSkyIrradiance(12.0, 172)
        val winterNoon = PowerModels.clearSkyIrradiance(12.0, 355)
        assertTrue(summerNoon > 900.0)
        assertTrue(winterNoon in 400.0..500.0)
        assertEquals(0.0, PowerModels.clearSkyIrradiance(7.0, 355), 0.0)
        assertTrue(PowerModels.clearSkyIrradiance(7.0, 172) > 0.0)
    }
}