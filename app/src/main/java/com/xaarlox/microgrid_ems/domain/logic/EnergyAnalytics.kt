package com.xaarlox.microgrid_ems.domain.logic

import com.xaarlox.microgrid_ems.domain.model.EnergyBucket
import com.xaarlox.microgrid_ems.domain.model.EnergySummary
import com.xaarlox.microgrid_ems.domain.model.MicrogridSnapshot

/**
 * Calculates energy indicators from the measurement history.
 * Interval energy: E = P · Δt, where Δt = intervalMinutes / 60 h
 */
object EnergyAnalytics {

    /**
     * Approximate CO2 emission factor of the power system, kg/kWh.
     * Used to estimate emissions avoided thanks to renewables
     */
    const val GRID_EMISSION_FACTOR_KG_PER_KWH = 0.37

    fun summarize(readings: List<MicrogridSnapshot>): EnergySummary {
        if (readings.isEmpty()) return EnergySummary()

        var pv = 0.0;
        var wind = 0.0;
        var load = 0.0
        var import = 0.0;
        var export = 0.0
        var charge = 0.0;
        var discharge = 0.0
        var curtailed = 0.0;
        var unserved = 0.0
        var socWeighted = 0.0;
        var totalHours = 0.0

        for (r in readings) {
            val h = r.intervalMinutes / 60.0
            pv += r.pvKw * h
            wind += r.windKw * h
            load += r.loadKw * h
            import += r.importKw * h
            export += r.exportKw * h
            charge += r.chargeKw * h
            discharge += r.dischargeKw * h
            curtailed += r.curtailedKw * h
            unserved += r.unservedKw * h
            socWeighted += r.socPercent * h
            totalHours += h
        }

        val generation = pv + wind
        val selfSufficiency =
            if (load > 0) ((load - import - unserved) / load * 100).coerceIn(0.0, 100.0) else 0.0
        val selfConsumption =
            if (generation > 0) ((generation - export - curtailed) / generation * 100).coerceIn(
                0.0,
                100.0
            ) else 0.0

        return EnergySummary(
            pvKwh = pv,
            windKwh = wind,
            loadKwh = load,
            importKwh = import,
            exportKwh = export,
            chargeKwh = charge,
            dischargeKwh = discharge,
            curtailedKwh = curtailed,
            unservedKwh = unserved,
            peakLoadKw = readings.maxOf { it.loadKw },
            peakGenerationKw = readings.maxOf { it.generationKw },
            averageSocPercent = if (totalHours > 0) socWeighted / totalHours else 0.0,
            selfSufficiencyPercent = selfSufficiency,
            selfConsumptionPercent = selfConsumption,
            co2AvoidedKg = (generation - curtailed).coerceAtLeast(0.0) * GRID_EMISSION_FACTOR_KG_PER_KWH,
            readingsCount = readings.size
        )
    }

    /** Aggregates readings into [bucketMinutes]-minute buckets (for the bar chart) */
    fun aggregate(readings: List<MicrogridSnapshot>, bucketMinutes: Int): List<EnergyBucket> {
        require(bucketMinutes > 0) { "bucketMinutes must be positive" }
        val bucketMillis = bucketMinutes * 60_000L
        return readings
            .groupBy { it.timestamp / bucketMillis * bucketMillis }
            .toSortedMap()
            .map { (start, group) ->
                EnergyBucket(
                    startTimestamp = start,
                    generationKwh = group.sumOf { it.generationKw * it.intervalMinutes / 60.0 },
                    loadKwh = group.sumOf { it.loadKw * it.intervalMinutes / 60.0 },
                    importKwh = group.sumOf { it.importKw * it.intervalMinutes / 60.0 },
                    exportKwh = group.sumOf { it.exportKw * it.intervalMinutes / 60.0 }
                )
            }
    }
}