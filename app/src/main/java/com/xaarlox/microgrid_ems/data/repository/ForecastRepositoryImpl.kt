package com.xaarlox.microgrid_ems.data.repository

import com.xaarlox.microgrid_ems.data.local.dao.ForecastDao
import com.xaarlox.microgrid_ems.data.local.toDomain
import com.xaarlox.microgrid_ems.data.local.toEntity
import com.xaarlox.microgrid_ems.data.remote.OpenMeteoApi
import com.xaarlox.microgrid_ems.data.remote.dto.toWeatherHours
import com.xaarlox.microgrid_ems.domain.model.DataOrigin
import com.xaarlox.microgrid_ems.domain.model.ForecastError
import com.xaarlox.microgrid_ems.domain.model.ForecastResult
import com.xaarlox.microgrid_ems.domain.model.WeatherForecast
import com.xaarlox.microgrid_ems.domain.repository.ForecastRepository
import com.xaarlox.microgrid_ems.domain.repository.TimeProvider
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.Locale

/**
 * Weather forecast repository with caching ("cache-first with TTL" strategy):
 *  1. If Room holds fresh data (younger than [ttlMillis]), return it without a request.
 *  2. Otherwise query Open-Meteo via Retrofit and replace the cache atomically.
 *  3. On a network error return Failure with the stale cache as a fallback (offline mode).
 */
class ForecastRepositoryImpl(
    private val api: OpenMeteoApi,
    private val dao: ForecastDao,
    private val timeProvider: TimeProvider,
    private val ttlMillis: Long = DEFAULT_TTL_MILLIS
) : ForecastRepository {

    override suspend fun getForecast(
        latitude: Double,
        longitude: Double,
        forceRefresh: Boolean
    ): ForecastResult {
        val key = locationKey(latitude, longitude)
        val cached = readCache(key, latitude, longitude)
        val isFresh = cached != null && timeProvider.now() - cached.fetchedAt < ttlMillis

        if (!forceRefresh && isFresh) {
            return ForecastResult.Success(cached!!, DataOrigin.CACHE)
        }

        return try {
            val hours = api.getForecast(latitude, longitude).toWeatherHours()
            if (hours.isEmpty()) {
                ForecastResult.Failure(ForecastError.EMPTY_RESPONSE, cached)
            } else {
                val fetchedAt = timeProvider.now()
                dao.replaceForLocation(
                    key,
                    hours.map { it.toEntity(key, latitude, longitude, fetchedAt) })
                ForecastResult.Success(
                    WeatherForecast(latitude, longitude, fetchedAt, hours),
                    DataOrigin.NETWORK
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ForecastResult.Failure(mapError(e), cached)
        }
    }

    private suspend fun readCache(
        key: String,
        latitude: Double,
        longitude: Double
    ): WeatherForecast? {
        val rows = try {
            dao.getForLocation(key)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            emptyList()
        }
        if (rows.isEmpty()) return null
        return WeatherForecast(
            latitude = latitude,
            longitude = longitude,
            fetchedAt = rows.minOf { it.fetchedAt },
            hours = rows.map { it.toDomain() }
        )
    }

    companion object {
        const val DEFAULT_TTL_MILLIS = 60 * 60 * 1000L

        /** Cache key: coordinates rounded to 0.01° (~1 km) */
        fun locationKey(latitude: Double, longitude: Double): String =
            String.format(Locale.US, "%.2f,%.2f", latitude, longitude)

        fun mapError(e: Throwable): ForecastError = when (e) {
            is SocketTimeoutException -> ForecastError.TIMEOUT
            is IOException -> ForecastError.NO_CONNECTION
            is HttpException -> ForecastError.SERVER
            else -> ForecastError.UNKNOWN
        }
    }
}