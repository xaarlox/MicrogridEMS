package com.xaarlox.microgrid_ems.data.remote.dto

import com.google.gson.annotations.SerializedName
import com.xaarlox.microgrid_ems.domain.model.WeatherHour

/**
 * Open-Meteo response DTO. All fields are nullable because Gson does not guarantee
 * non-null values for Kotlin types, so validation happens during mapping
 */
data class OpenMeteoResponse(
    @SerializedName("latitude") val latitude: Double? = null,
    @SerializedName("longitude") val longitude: Double? = null,
    @SerializedName("timezone") val timezone: String? = null,
    @SerializedName("hourly") val hourly: HourlyDto? = null
)

data class HourlyDto(
    @SerializedName("time") val time: List<String>? = null,
    @SerializedName("temperature_2m") val temperature: List<Double?>? = null,
    @SerializedName("shortwave_radiation") val radiation: List<Double?>? = null,
    @SerializedName("wind_speed_10m") val windSpeed: List<Double?>? = null,
    @SerializedName("cloud_cover") val cloudCover: List<Double?>? = null
)

/**
 * Converts parallel arrays of hourly values into a list of [WeatherHour].
 * Hours with missing (null) values are dropped
 */
fun OpenMeteoResponse.toWeatherHours(): List<WeatherHour> {
    val h = hourly ?: return emptyList()
    val times = h.time ?: return emptyList()
    return times.indices.mapNotNull { i ->
        val temperature = h.temperature?.getOrNull(i) ?: return@mapNotNull null
        val radiation = h.radiation?.getOrNull(i) ?: return@mapNotNull null
        val wind = h.windSpeed?.getOrNull(i) ?: return@mapNotNull null
        val cloud = h.cloudCover?.getOrNull(i) ?: 0.0
        val time = times[i]
        if (time.length < 13) return@mapNotNull null
        WeatherHour(
            time = time,
            temperatureC = temperature,
            irradianceWm2 = radiation.coerceAtLeast(0.0),
            windSpeed10mMs = wind.coerceAtLeast(0.0),
            cloudCoverPercent = cloud.coerceIn(0.0, 100.0)
        )
    }
}