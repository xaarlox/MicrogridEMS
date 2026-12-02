package com.xaarlox.microgrid_ems.domain.logic

import kotlin.math.PI
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/**
 * Physical generation models of renewable sources.
 * Pure functions without Android dependencies — covered by unit tests
 */
object PowerModels {

    /** Irradiance at standard test conditions (STC), W/m² */
    const val STC_IRRADIANCE = 1000.0

    /** Power temperature coefficient of silicon modules, 1/°C */
    const val PV_TEMP_COEFFICIENT = -0.004

    /** Nominal operating cell temperature (NOCT), °C */
    const val NOCT = 45.0

    /** Typical small wind turbine power curve parameters, m/s */
    const val WIND_CUT_IN = 3.0
    const val WIND_RATED = 12.0
    const val WIND_CUT_OUT = 25.0

    /** Wind shear power-law exponent (open terrain) */
    const val WIND_SHEAR_ALPHA = 0.143
    const val HUB_HEIGHT_M = 30.0

    /** PV cell temperature using the NOCT model */
    fun cellTemperature(ambientC: Double, irradianceWm2: Double): Double =
        ambientC + (NOCT - 20.0) / 800.0 * irradianceWm2

    /**
     * PV power accounting for irradiance and temperature losses:
     * P = Prated · G / G_STC · (1 + γ · (Tc − 25))
     */
    fun pvPowerKw(ratedKw: Double, irradianceWm2: Double, ambientC: Double): Double {
        if (ratedKw <= 0.0 || irradianceWm2 <= 0.0) return 0.0
        val tCell = cellTemperature(ambientC, irradianceWm2)
        val power =
            ratedKw * irradianceWm2 / STC_IRRADIANCE * (1 + PV_TEMP_COEFFICIENT * (tCell - 25.0))
        return power.coerceIn(0.0, ratedKw * 1.1)
    }

    /**
     * Wind turbine power from a piecewise power curve:
     * 0 below cut-in speed, cubic region up to rated speed,
     * rated power up to cut-out speed
     */
    fun windPowerKw(ratedKw: Double, windSpeedMs: Double): Double {
        if (ratedKw <= 0.0) return 0.0
        return when {
            windSpeedMs < WIND_CUT_IN || windSpeedMs >= WIND_CUT_OUT -> 0.0
            windSpeedMs >= WIND_RATED -> ratedKw
            else -> ratedKw * (windSpeedMs.pow(3) - WIND_CUT_IN.pow(3)) / (WIND_RATED.pow(3) - WIND_CUT_IN.pow(
                3
            ))
        }
    }

    /** Converts wind speed from anemometer height to hub height (power law) */
    fun windSpeedAtHub(
        speedAtRefMs: Double, refHeightM: Double = 10.0, hubHeightM: Double = HUB_HEIGHT_M
    ): Double = max(0.0, speedAtRefMs) * (hubHeightM / refHeightM).pow(WIND_SHEAR_ALPHA)

    /** Seasonal factor from −1 (winter solstice) to +1 (summer solstice) */
    fun seasonFactor(dayOfYear: Int): Double = sin(2 * PI * (dayOfYear - 80) / 365.0)

    /**
     * Simplified clear-sky irradiance model for latitude ~50° N.
     * Day length 8–16 h, peak irradiance 450–950 W/m² depending on the season
     */
    fun clearSkyIrradiance(hourOfDay: Double, dayOfYear: Int): Double {
        val season = seasonFactor(dayOfYear)
        val dayLength = 12.0 + 4.0 * season
        val sunrise = 12.0 - dayLength / 2
        val sunset = 12.0 + dayLength / 2
        if (hourOfDay <= sunrise || hourOfDay >= sunset) return 0.0
        val peak = 700.0 + 250.0 * season
        return peak * sin(PI * (hourOfDay - sunrise) / dayLength)
    }

    /** Air temperature: seasonal mean + daily variation peaking at 15:00 */
    fun ambientTemperature(hourOfDay: Double, dayOfYear: Int): Double {
        val seasonalMean = 8.0 + 12.0 * seasonFactor(dayOfYear)
        return seasonalMean + 5.0 * sin(2 * PI * (hourOfDay - 9.0) / 24.0)
    }
}