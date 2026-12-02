package com.xaarlox.microgrid_ems.domain

import com.xaarlox.microgrid_ems.domain.logic.ForecastEstimator
import com.xaarlox.microgrid_ems.domain.logic.PowerModels
import com.xaarlox.microgrid_ems.domain.model.InstalledCapacity
import com.xaarlox.microgrid_ems.domain.model.WeatherHour
import org.junit.Assert.assertEquals
import org.junit.Test

class ForecastEstimatorTest {

    private fun hour(time: String, irradiance: Double, wind: Double = 0.0, temp: Double = 25.0) =
        WeatherHour(
            time,
            temperatureC = temp,
            irradianceWm2 = irradiance,
            windSpeed10mMs = wind,
            cloudCoverPercent = 50.0
        )

    @Test
    fun `groups hours by day and sums energy`() {
        val hours = listOf(
            hour("2026-12-03T12:00", 500.0),
            hour("2026-12-02T11:00", 200.0),
            hour("2026-12-02T12:00", 400.0, wind = 8.0)
        )
        val capacity = InstalledCapacity(solarKw = 10.0, windKw = 20.0)
        val days = ForecastEstimator.estimate(hours, capacity)

        assertEquals(listOf("2026-12-02", "2026-12-03"), days.map { it.date })
        val first = days.first()
        val expectedPv =
            PowerModels.pvPowerKw(10.0, 200.0, 25.0) + PowerModels.pvPowerKw(10.0, 400.0, 25.0)
        assertEquals(expectedPv, first.pvKwh, 1e-9)
        assertEquals(
            PowerModels.windPowerKw(20.0, PowerModels.windSpeedAtHub(8.0)),
            first.windKwh,
            1e-9
        )
        assertEquals(12, first.peakHour)
        assertEquals(2, first.hours.size)
    }

    @Test
    fun `zero capacity gives zero generation`() {
        val days = ForecastEstimator.estimate(
            listOf(hour("2026-12-02T12:00", 800.0, wind = 10.0)),
            InstalledCapacity()
        )
        assertEquals(0.0, days.single().totalKwh, 0.0)
    }
}