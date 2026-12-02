package com.xaarlox.microgrid_ems.domain.logic

import com.xaarlox.microgrid_ems.domain.model.DailyForecast
import com.xaarlox.microgrid_ems.domain.model.ForecastHour
import com.xaarlox.microgrid_ems.domain.model.InstalledCapacity
import com.xaarlox.microgrid_ems.domain.model.WeatherHour

/** Microgrid generation forecast based on the weather forecast and installed capacity */
object ForecastEstimator {

    fun estimateHour(weather: WeatherHour, capacity: InstalledCapacity): ForecastHour {
        val pv =
            PowerModels.pvPowerKw(capacity.solarKw, weather.irradianceWm2, weather.temperatureC)
        val hubSpeed = PowerModels.windSpeedAtHub(weather.windSpeed10mMs)
        val wind = PowerModels.windPowerKw(capacity.windKw, hubSpeed)
        return ForecastHour(weather = weather, pvKw = pv, windKw = wind)
    }

    /** Groups the hourly forecast by day; hourly energy = power × 1 h */
    fun estimate(hours: List<WeatherHour>, capacity: InstalledCapacity): List<DailyForecast> =
        hours.sortedBy { it.time }.groupBy { it.date }.map { (date, dayHours) ->
            val estimated = dayHours.map { estimateHour(it, capacity) }
            val peak = estimated.maxByOrNull { it.totalKw }
            DailyForecast(
                date = date,
                pvKwh = estimated.sumOf { it.pvKw },
                windKwh = estimated.sumOf { it.windKw },
                peakKw = peak?.totalKw ?: 0.0,
                peakHour = peak?.weather?.hour ?: 0,
                avgCloudCover = dayHours.map { it.cloudCoverPercent }.average(),
                avgTemperatureC = dayHours.map { it.temperatureC }.average(),
                hours = estimated
            )
        }
}