package com.xaarlox.microgrid_ems.domain.model

/**
 * Hourly forecast weather data.
 *
 * @property time local time in ISO-8601 format without seconds: "2026-12-02T13:00"
 */
data class WeatherHour(
    val time: String,
    val temperatureC: Double,
    val irradianceWm2: Double,
    val windSpeed10mMs: Double,
    val cloudCoverPercent: Double
) {
    val date: String get() = time.take(10)
    val hour: Int get() = time.substring(11, 13).toIntOrNull() ?: 0
}

data class WeatherForecast(
    val latitude: Double,
    val longitude: Double,
    val fetchedAt: Long,
    val hours: List<WeatherHour>
)

/** Where the forecast data came from */
enum class DataOrigin { NETWORK, CACHE }

enum class ForecastError(val message: String) {
    NO_CONNECTION("Немає з'єднання з мережею"),
    TIMEOUT("Сервер не відповідає"),
    SERVER("Помилка сервера прогнозів"),
    EMPTY_RESPONSE("Сервер повернув порожній прогноз"),
    UNKNOWN("Невідома помилка")
}

sealed interface ForecastResult {
    data class Success(
        val forecast: WeatherForecast,
        val origin: DataOrigin
    ) : ForecastResult

    /** Loading error; [fallback] holds stale cached data, if any */
    data class Failure(
        val error: ForecastError,
        val fallback: WeatherForecast?
    ) : ForecastResult
}

/** Estimated generation for a forecast hour */
data class ForecastHour(
    val weather: WeatherHour,
    val pvKw: Double,
    val windKw: Double
) {
    val totalKw: Double get() = pvKw + windKw
}

/** Daily generation forecast */
data class DailyForecast(
    val date: String,
    val pvKwh: Double,
    val windKwh: Double,
    val peakKw: Double,
    val peakHour: Int,
    val avgCloudCover: Double,
    val avgTemperatureC: Double,
    val hours: List<ForecastHour>
) {
    val totalKwh: Double get() = pvKwh + windKwh
}