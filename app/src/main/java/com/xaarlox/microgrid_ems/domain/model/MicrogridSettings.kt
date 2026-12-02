package com.xaarlox.microgrid_ems.domain.model

/**
 * Microgrid and energy management system (EMS) settings.
 *
 * @property baseLoadKw average consumer load, kW
 * @property gridLimitKw power exchange limit with the external grid, kW
 * @property socMinPercent minimum allowed BESS state of charge (deep-discharge protection)
 * @property socMaxPercent maximum BESS state of charge
 * @property lowSocAlarmPercent low state-of-charge warning threshold
 * @property minutesPerTick simulated minutes per simulation step (1 s of real time)
 */
data class MicrogridSettings(
    val locationName: String = "Київ",
    val latitude: Double = 50.45,
    val longitude: Double = 30.52,
    val baseLoadKw: Double = 45.0,
    val gridLimitKw: Double = 60.0,
    val socMinPercent: Double = 10.0,
    val socMaxPercent: Double = 95.0,
    val lowSocAlarmPercent: Double = 20.0,
    val minutesPerTick: Int = 5,
    val simulationEnabled: Boolean = true
)

/** Fault scenarios the operator can simulate from the main screen */
data class FaultState(
    val gridOutage: Boolean = false,
    val peakLoad: Boolean = false,
    val heavyClouds: Boolean = false,
    val windCalm: Boolean = false
) {
    val anyActive: Boolean get() = gridOutage || peakLoad || heavyClouds || windCalm
}