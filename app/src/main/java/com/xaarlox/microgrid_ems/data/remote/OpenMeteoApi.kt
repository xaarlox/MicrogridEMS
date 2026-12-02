package com.xaarlox.microgrid_ems.data.remote

import com.xaarlox.microgrid_ems.data.remote.dto.OpenMeteoResponse
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Open-Meteo REST API (https://open-meteo.com) — free, no API key required.
 * Example request:
 * /v1/forecast?latitude=50.45&longitude=30.52&hourly=temperature_2m,shortwave_radiation,
 * wind_speed_10m,cloud_cover&forecast_days=3&timezone=auto&wind_speed_unit=ms
 */
interface OpenMeteoApi {

    @GET("v1/forecast")
    suspend fun getForecast(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("hourly") hourly: String = HOURLY_PARAMS,
        @Query("forecast_days") forecastDays: Int = 3,
        @Query("timezone") timezone: String = "auto",
        @Query("wind_speed_unit") windSpeedUnit: String = "ms"
    ): OpenMeteoResponse

    companion object {
        const val BASE_URL = "https://api.open-meteo.com/"
        const val HOURLY_PARAMS = "temperature_2m,shortwave_radiation,wind_speed_10m,cloud_cover"
    }
}