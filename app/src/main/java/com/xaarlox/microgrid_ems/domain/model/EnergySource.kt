package com.xaarlox.microgrid_ems.domain.model

/** Microgrid energy asset type */
enum class SourceType(val title: String, val shortTitle: String) {
    SOLAR("Сонячна електростанція", "СЕС"),
    WIND("Вітрова установка", "ВЕУ"),
    BATTERY("Накопичувач енергії", "BESS")
}

/**
 * Energy asset registered in the microgrid.
 *
 * @property ratedPowerKw rated power, kW (for BESS — maximum charge/discharge power)
 * @property capacityKwh storage capacity, kWh (only for [SourceType.BATTERY])
 * @property isActive whether the asset takes part in the microgrid balance
 */
data class EnergySource(
    val id: Long = 0,
    val name: String,
    val type: SourceType,
    val ratedPowerKw: Double,
    val capacityKwh: Double = 0.0,
    val isActive: Boolean = true,
    val createdAt: Long = 0
)

/** Total installed capacity of active assets, grouped by type */
data class InstalledCapacity(
    val solarKw: Double = 0.0,
    val windKw: Double = 0.0,
    val batteryPowerKw: Double = 0.0,
    val batteryCapacityKwh: Double = 0.0
) {
    val renewableKw: Double get() = solarKw + windKw
    val hasBattery: Boolean get() = batteryCapacityKwh > 0.0 && batteryPowerKw > 0.0

    companion object {
        fun from(sources: List<EnergySource>): InstalledCapacity {
            val active = sources.filter { it.isActive }
            return InstalledCapacity(
                solarKw = active.filter { it.type == SourceType.SOLAR }.sumOf { it.ratedPowerKw },
                windKw = active.filter { it.type == SourceType.WIND }.sumOf { it.ratedPowerKw },
                batteryPowerKw = active.filter { it.type == SourceType.BATTERY }
                    .sumOf { it.ratedPowerKw },
                batteryCapacityKwh = active.filter { it.type == SourceType.BATTERY }
                    .sumOf { it.capacityKwh }
            )
        }
    }
}