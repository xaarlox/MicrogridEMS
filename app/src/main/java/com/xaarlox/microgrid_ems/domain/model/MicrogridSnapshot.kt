package com.xaarlox.microgrid_ems.domain.model

/**
 * Instantaneous microgrid state at [timestamp] (simulated time).
 *
 * Power flow sign conventions:
 *  - [batteryKw] > 0 — battery charging, < 0 — discharging;
 *  - [gridKw] > 0 — grid import, < 0 — grid export.
 *
 * Power balance at every moment:
 * pv + wind + import + discharge + unserved = load + charge + export + curtailed
 */
data class MicrogridSnapshot(
    val timestamp: Long,
    val intervalMinutes: Int,
    val pvKw: Double,
    val windKw: Double,
    val loadKw: Double,
    val batteryKw: Double,
    val gridKw: Double,
    val curtailedKw: Double,
    val unservedKw: Double,
    val socPercent: Double,
    val voltageV: Double,
    val frequencyHz: Double,
    val gridAvailable: Boolean,
    val irradianceWm2: Double,
    val windSpeedMs: Double,
    val ambientTempC: Double
) {
    val generationKw: Double get() = pvKw + windKw
    val importKw: Double get() = gridKw.coerceAtLeast(0.0)
    val exportKw: Double get() = (-gridKw).coerceAtLeast(0.0)
    val chargeKw: Double get() = batteryKw.coerceAtLeast(0.0)
    val dischargeKw: Double get() = (-batteryKw).coerceAtLeast(0.0)

    /** Share of load covered by local generation and BESS, % */
    val localCoveragePercent: Double
        get() = if (loadKw <= 0.0) 100.0
        else ((loadKw - importKw - unservedKw) / loadKw * 100.0).coerceIn(0.0, 100.0)

    /** Microgrid operating mode */
    val mode: OperatingMode
        get() = when {
            !gridAvailable -> OperatingMode.ISLANDED
            gridKw < -0.05 -> OperatingMode.EXPORTING
            gridKw > 0.05 -> OperatingMode.IMPORTING
            else -> OperatingMode.BALANCED
        }
}

enum class OperatingMode(val title: String) {
    ISLANDED("Острівний режим"),
    EXPORTING("Експорт у мережу"),
    IMPORTING("Імпорт з мережі"),
    BALANCED("Збалансовано")
}