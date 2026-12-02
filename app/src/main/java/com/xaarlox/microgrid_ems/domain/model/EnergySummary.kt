package com.xaarlox.microgrid_ems.domain.model

/** Microgrid energy indicators for a period */
data class EnergySummary(
    val pvKwh: Double = 0.0,
    val windKwh: Double = 0.0,
    val loadKwh: Double = 0.0,
    val importKwh: Double = 0.0,
    val exportKwh: Double = 0.0,
    val chargeKwh: Double = 0.0,
    val dischargeKwh: Double = 0.0,
    val curtailedKwh: Double = 0.0,
    val unservedKwh: Double = 0.0,
    val peakLoadKw: Double = 0.0,
    val peakGenerationKw: Double = 0.0,
    val averageSocPercent: Double = 0.0,
    /** Share of consumed energy covered without grid import, % */
    val selfSufficiencyPercent: Double = 0.0,
    /** Share of generated energy consumed inside the microgrid, % */
    val selfConsumptionPercent: Double = 0.0,
    /** CO2 emissions avoided thanks to renewables, kg */
    val co2AvoidedKg: Double = 0.0,
    val readingsCount: Int = 0
) {
    val generationKwh: Double get() = pvKwh + windKwh
}

/** Energy per aggregation interval (for charts) */
data class EnergyBucket(
    val startTimestamp: Long,
    val generationKwh: Double,
    val loadKwh: Double,
    val importKwh: Double,
    val exportKwh: Double
)