package com.xaarlox.microgrid_ems.domain.simulation

import com.xaarlox.microgrid_ems.domain.logic.BatteryState
import com.xaarlox.microgrid_ems.domain.logic.DispatchInput
import com.xaarlox.microgrid_ems.domain.logic.EmsDispatcher
import com.xaarlox.microgrid_ems.domain.logic.PowerModels
import com.xaarlox.microgrid_ems.domain.model.FaultState
import com.xaarlox.microgrid_ems.domain.model.InstalledCapacity
import com.xaarlox.microgrid_ems.domain.model.MicrogridSettings
import com.xaarlox.microgrid_ems.domain.model.MicrogridSnapshot
import java.util.Calendar
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.random.Random

/** Inputs of a single simulation step */
data class SimulationConfig(
    val settings: MicrogridSettings,
    val capacity: InstalledCapacity,
    val faults: FaultState
)

/**
 * Daily load profile (as a fraction of base load):
 * night minimum, morning peak ~8:00, daytime commercial load, evening peak ~19:00
 */
object LoadProfile {
    fun factor(hourOfDay: Double, weekend: Boolean): Double {
        val night = 0.55
        val morningPeak = 0.30 * exp(-(hourOfDay - 8.0) * (hourOfDay - 8.0) / 3.0)
        val eveningPeak = 0.50 * exp(-(hourOfDay - 19.0) * (hourOfDay - 19.0) / 5.0)
        val business = if (!weekend && hourOfDay in 9.0..17.0) 0.30 else 0.0
        val base = night + morningPeak + eveningPeak + business
        return if (weekend) base * 0.85 else base
    }
}

/**
 * Microgrid simulation model: generates weather (random cloud and wind processes),
 * load, runs EMS dispatch and computes power quality indicators.
 *
 * The model is deterministic for a given [random], which makes it testable
 */
class MicrogridSimulator(
    private val random: Random = Random.Default,
    initialWindSpeed: Double = 6.0,
    initialCloudFactor: Double = 0.8
) {
    /** Cloud transparency factor 0.15..1 (1 — clear sky) */
    var cloudFactor: Double = initialCloudFactor
        private set

    /** Wind speed at hub height, m/s */
    var windSpeed: Double = initialWindSpeed
        private set

    fun step(timestamp: Long, config: SimulationConfig, previousSoc: Double): MicrogridSnapshot {
        val settings = config.settings
        val faults = config.faults
        val capacity = config.capacity
        val dtHours = settings.minutesPerTick / 60.0

        val calendar = Calendar.getInstance().apply { timeInMillis = timestamp }
        val hour = calendar.get(Calendar.HOUR_OF_DAY) + calendar.get(Calendar.MINUTE) / 60.0
        val dayOfYear = calendar.get(Calendar.DAY_OF_YEAR)
        val dayOfWeek = calendar.get(Calendar.DAY_OF_WEEK)
        val weekend = dayOfWeek == Calendar.SATURDAY || dayOfWeek == Calendar.SUNDAY

        // Weather: mean-reverting random walks
        cloudFactor =
            (cloudFactor + 0.04 * (0.75 - cloudFactor) + gaussian() * 0.06).coerceIn(0.15, 1.0)
        windSpeed = (windSpeed + 0.12 * (6.5 - windSpeed) + gaussian() * 0.9).coerceIn(0.0, 28.0)
        val effectiveCloud = if (faults.heavyClouds) minOf(cloudFactor, 0.2) else cloudFactor
        val effectiveWind = if (faults.windCalm) minOf(windSpeed, 1.5) else windSpeed

        val irradiance = PowerModels.clearSkyIrradiance(hour, dayOfYear) * effectiveCloud
        val ambient = PowerModels.ambientTemperature(hour, dayOfYear) + gaussian() * 0.5

        // Renewable generation
        val pv = PowerModels.pvPowerKw(capacity.solarKw, irradiance, ambient)
        val wind = PowerModels.windPowerKw(capacity.windKw, effectiveWind)

        // Load
        val peakMultiplier = if (faults.peakLoad) 1.8 else 1.0
        val load = (settings.baseLoadKw * LoadProfile.factor(hour, weekend) * peakMultiplier *
                (1 + gaussian() * 0.04)).coerceAtLeast(0.0)

        // EMS dispatch
        val gridAvailable = !faults.gridOutage
        val dispatch = EmsDispatcher.dispatch(
            DispatchInput(
                pvKw = pv,
                windKw = wind,
                loadKw = load,
                battery = BatteryState(
                    capacityKwh = capacity.batteryCapacityKwh,
                    maxPowerKw = capacity.batteryPowerKw,
                    socPercent = previousSoc
                ),
                socMinPercent = settings.socMinPercent,
                socMaxPercent = settings.socMaxPercent,
                gridAvailable = gridAvailable,
                gridLimitKw = settings.gridLimitKw,
                dtHours = dtHours
            )
        )

        // Power quality
        val deficitRatio = if (load > 0) dispatch.unservedKw / load else 0.0
        val (voltage, frequency) = if (gridAvailable) {
            // Stiff grid: import lowers the voltage, export raises it
            val gridRatio =
                if (settings.gridLimitKw > 0) dispatch.gridKw / settings.gridLimitKw else 0.0
            val u = 230.0 * (1 + gaussian() * 0.006) - 9.0 * gridRatio
            val f = 50.0 + gaussian() * 0.02
            u to f
        } else {
            // Island mode: the BESS inverter holds frequency and voltage; a deficit makes them sag
            val surplusRatio = if (load > 0) dispatch.curtailedKw / load else 0.0
            val u = 230.0 * (1 + gaussian() * 0.012) - 30.0 * deficitRatio
            val f =
                50.0 + gaussian() * 0.08 - 3.5 * deficitRatio + 0.6 * surplusRatio.coerceAtMost(1.0)
            u to f
        }

        return MicrogridSnapshot(
            timestamp = timestamp,
            intervalMinutes = settings.minutesPerTick,
            pvKw = pv,
            windKw = wind,
            loadKw = load,
            batteryKw = dispatch.batteryKw,
            gridKw = dispatch.gridKw,
            curtailedKw = dispatch.curtailedKw,
            unservedKw = dispatch.unservedKw,
            socPercent = dispatch.socPercent,
            voltageV = voltage,
            frequencyHz = frequency,
            gridAvailable = gridAvailable,
            irradianceWm2 = irradiance,
            windSpeedMs = effectiveWind,
            ambientTempC = ambient
        )
    }

    /** Standard normal N(0,1) sample via the Box–Muller transform */
    private fun gaussian(): Double {
        val u1 = random.nextDouble().coerceAtLeast(1e-12)
        val u2 = random.nextDouble()
        return sqrt(-2.0 * ln(u1)) * cos(2.0 * PI * u2)
    }
}