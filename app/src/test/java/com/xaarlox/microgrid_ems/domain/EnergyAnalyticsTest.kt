package com.xaarlox.microgrid_ems.domain

import com.xaarlox.microgrid_ems.domain.logic.EnergyAnalytics
import com.xaarlox.microgrid_ems.testutil.snapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EnergyAnalyticsTest {

    private val hour = 3_600_000L

    @Test
    fun `empty history gives zero summary`() {
        val s = EnergyAnalytics.summarize(emptyList())
        assertEquals(0, s.readingsCount)
        assertEquals(0.0, s.loadKwh, 0.0)
    }

    @Test
    fun `energy is integrated over intervals`() {
        val readings = listOf(
            snapshot(
                timestamp = 0,
                intervalMinutes = 60,
                pvKw = 30.0,
                loadKw = 20.0,
                gridKw = -10.0,
                socPercent = 40.0
            ),
            snapshot(
                timestamp = hour,
                intervalMinutes = 30,
                windKw = 10.0,
                loadKw = 40.0,
                gridKw = 30.0,
                socPercent = 70.0
            )
        )
        val s = EnergyAnalytics.summarize(readings)

        assertEquals(30.0, s.pvKwh, 1e-9)
        assertEquals(5.0, s.windKwh, 1e-9)
        assertEquals(40.0, s.loadKwh, 1e-9)
        assertEquals(15.0, s.importKwh, 1e-9)
        assertEquals(10.0, s.exportKwh, 1e-9)
        assertEquals(40.0, s.peakLoadKw, 1e-9)
        assertEquals(62.5, s.selfSufficiencyPercent, 1e-9)
        assertEquals(25.0 / 35.0 * 100, s.selfConsumptionPercent, 1e-9)
        assertEquals(50.0, s.averageSocPercent, 1e-9)
        assertEquals(35.0 * EnergyAnalytics.GRID_EMISSION_FACTOR_KG_PER_KWH, s.co2AvoidedKg, 1e-9)
    }

    @Test
    fun `aggregation groups readings into buckets`() {
        val readings = (0 until 12).map { i ->
            snapshot(timestamp = i * 15 * 60_000L, intervalMinutes = 15, pvKw = 4.0, loadKw = 8.0)
        }
        val buckets = EnergyAnalytics.aggregate(readings, bucketMinutes = 60)
        assertEquals(3, buckets.size)
        buckets.forEach {
            assertEquals(4.0, it.generationKwh, 1e-9)
            assertEquals(8.0, it.loadKwh, 1e-9)
        }
        assertTrue(buckets.zipWithNext().all { (a, b) -> a.startTimestamp < b.startTimestamp })
    }
}