package com.xaarlox.microgrid_ems.domain.logic

/** Battery state before a dispatch step */
data class BatteryState(
    val capacityKwh: Double,
    val maxPowerKw: Double,
    val socPercent: Double,
    val chargeEfficiency: Double = 0.95,
    val dischargeEfficiency: Double = 0.95
)

data class DispatchInput(
    val pvKw: Double,
    val windKw: Double,
    val loadKw: Double,
    val battery: BatteryState,
    val socMinPercent: Double,
    val socMaxPercent: Double,
    val gridAvailable: Boolean,
    val gridLimitKw: Double,
    val dtHours: Double
)

/**
 * Dispatch result.
 * @property batteryKw > 0 — charging, < 0 — discharging
 * @property gridKw > 0 — import, < 0 — export
 */
data class DispatchResult(
    val batteryKw: Double,
    val gridKw: Double,
    val curtailedKw: Double,
    val unservedKw: Double,
    val socPercent: Double
)

/**
 * Energy management system (EMS) algorithm that prioritizes self-consumption:
 *
 * Generation surplus: 1) charge BESS → 2) export to grid (up to the limit) → 3) curtail generation.
 * Generation deficit: 1) discharge BESS → 2) import from grid (up to the limit) → 3) shed load.
 *
 * BESS power is limited both by the inverter rating and by the energy available
 * within [socMin; socMax], taking charge/discharge efficiency into account.
 */
object EmsDispatcher {

    fun dispatch(input: DispatchInput): DispatchResult {
        require(input.dtHours > 0.0) { "dtHours must be positive" }
        val battery = input.battery
        val generation = input.pvKw.coerceAtLeast(0.0) + input.windKw.coerceAtLeast(0.0)
        val load = input.loadKw.coerceAtLeast(0.0)
        val net = generation - load
        val gridLimit = if (input.gridAvailable) input.gridLimitKw.coerceAtLeast(0.0) else 0.0
        val hasBattery = battery.capacityKwh > 0.0 && battery.maxPowerKw > 0.0

        return if (net >= 0.0) {
            // Surplus: charge the BESS, export the rest
            val maxCharge = if (hasBattery) {
                val roomKwh =
                    ((input.socMaxPercent - battery.socPercent) / 100.0 * battery.capacityKwh)
                        .coerceAtLeast(0.0)
                minOf(battery.maxPowerKw, roomKwh / (battery.chargeEfficiency * input.dtHours))
            } else 0.0
            val charge = minOf(net, maxCharge)
            val export = minOf(net - charge, gridLimit)
            val curtailed = (net - charge - export).coerceAtLeast(0.0)
            DispatchResult(
                batteryKw = charge,
                gridKw = -export,
                curtailedKw = curtailed,
                unservedKw = 0.0,
                socPercent = updatedSoc(battery, charge, input.dtHours)
            )
        } else {
            // Deficit: discharge the BESS, import the rest
            val deficit = -net
            val maxDischarge = if (hasBattery) {
                val availableKwh =
                    ((battery.socPercent - input.socMinPercent) / 100.0 * battery.capacityKwh)
                        .coerceAtLeast(0.0)
                minOf(
                    battery.maxPowerKw,
                    availableKwh * battery.dischargeEfficiency / input.dtHours
                )
            } else 0.0
            val discharge = minOf(deficit, maxDischarge)
            val import = minOf(deficit - discharge, gridLimit)
            val unserved = (deficit - discharge - import).coerceAtLeast(0.0)
            DispatchResult(
                batteryKw = -discharge,
                gridKw = import,
                curtailedKw = 0.0,
                unservedKw = unserved,
                socPercent = updatedSoc(battery, -discharge, input.dtHours)
            )
        }
    }

    /** New SoC with efficiency: charging stores P·η, discharging draws P/η from the battery */
    private fun updatedSoc(battery: BatteryState, batteryKw: Double, dtHours: Double): Double {
        if (battery.capacityKwh <= 0.0) return battery.socPercent
        val deltaKwh = if (batteryKw >= 0) {
            batteryKw * dtHours * battery.chargeEfficiency
        } else {
            batteryKw * dtHours / battery.dischargeEfficiency
        }
        return (battery.socPercent + deltaKwh / battery.capacityKwh * 100.0).coerceIn(0.0, 100.0)
    }
}