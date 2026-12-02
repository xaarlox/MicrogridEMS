package com.xaarlox.microgrid_ems.data

import com.xaarlox.microgrid_ems.data.remote.dto.HourlyDto
import com.xaarlox.microgrid_ems.data.remote.dto.OpenMeteoResponse
import com.xaarlox.microgrid_ems.data.remote.dto.toWeatherHours
import com.xaarlox.microgrid_ems.data.repository.ForecastRepositoryImpl
import com.xaarlox.microgrid_ems.domain.model.DataOrigin
import com.xaarlox.microgrid_ems.domain.model.ForecastError
import com.xaarlox.microgrid_ems.domain.model.ForecastResult
import com.xaarlox.microgrid_ems.testutil.FakeForecastDao
import com.xaarlox.microgrid_ems.testutil.FakeOpenMeteoApi
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException
import java.net.SocketTimeoutException

class ForecastRepositoryImplTest {

    private val api = FakeOpenMeteoApi()
    private val dao = FakeForecastDao()
    private var now = 1_000_000L
    private val ttl = 60 * 60 * 1000L
    private val repository = ForecastRepositoryImpl(api, dao, { now }, ttl)

    private val lat = 50.45
    private val lon = 30.52

    @Test
    fun `network result is returned and cached`() = runTest {
        val result = repository.getForecast(lat, lon, forceRefresh = false)

        assertTrue(result is ForecastResult.Success)
        result as ForecastResult.Success
        assertEquals(DataOrigin.NETWORK, result.origin)
        assertEquals(48, result.forecast.hours.size)
        assertEquals(48, dao.rows.size)
        assertTrue(dao.rows.all { it.locationKey == "50.45,30.52" && it.fetchedAt == now })
    }

    @Test
    fun `fresh cache is used without network call`() = runTest {
        repository.getForecast(lat, lon, false)
        now += ttl / 2
        val result = repository.getForecast(lat, lon, false)

        assertEquals(1, api.calls)
        assertEquals(DataOrigin.CACHE, (result as ForecastResult.Success).origin)
    }

    @Test
    fun `expired cache and force refresh trigger network`() = runTest {
        repository.getForecast(lat, lon, false)
        now += ttl + 1
        repository.getForecast(lat, lon, false)
        assertEquals(2, api.calls)

        repository.getForecast(lat, lon, forceRefresh = true)
        assertEquals(3, api.calls)
    }

    @Test
    fun `network error falls back to cached data`() = runTest {
        repository.getForecast(lat, lon, false)
        now += ttl + 1
        api.error = IOException("no route to host")

        val result = repository.getForecast(lat, lon, false)
        assertTrue(result is ForecastResult.Failure)
        result as ForecastResult.Failure
        assertEquals(ForecastError.NO_CONNECTION, result.error)
        assertNotNull(result.fallback)
        assertEquals(48, result.fallback!!.hours.size)
    }

    @Test
    fun `error without cache has no fallback`() = runTest {
        api.error = SocketTimeoutException("timeout")
        val result = repository.getForecast(lat, lon, false) as ForecastResult.Failure
        assertEquals(ForecastError.TIMEOUT, result.error)
        assertNull(result.fallback)
    }

    @Test
    fun `http error is mapped to server error`() = runTest {
        api.error = HttpException(Response.error<Any>(503, "".toResponseBody()))
        val result = repository.getForecast(lat, lon, false) as ForecastResult.Failure
        assertEquals(ForecastError.SERVER, result.error)
    }

    @Test
    fun `empty response is reported`() = runTest {
        api.response = OpenMeteoResponse(hourly = HourlyDto(time = emptyList()))
        val result = repository.getForecast(lat, lon, false) as ForecastResult.Failure
        assertEquals(ForecastError.EMPTY_RESPONSE, result.error)
    }

    @Test
    fun `broken cache does not prevent network load`() = runTest {
        dao.failReads = true
        val result = repository.getForecast(lat, lon, false)
        assertTrue(result is ForecastResult.Success)
    }

    @Test
    fun `dto mapping drops incomplete hours and clamps values`() {
        val dto = OpenMeteoResponse(
            hourly = HourlyDto(
                time = listOf("2026-12-02T00:00", "2026-12-02T01:00", "2026-12-02T02:00"),
                temperature = listOf(1.0, null, 3.0),
                radiation = listOf(-2.0, 0.0, 100.0),
                windSpeed = listOf(5.0, 6.0, -1.0),
                cloudCover = listOf(150.0, 50.0, null)
            )
        )
        val hours = dto.toWeatherHours()
        assertEquals(listOf("2026-12-02T00:00", "2026-12-02T02:00"), hours.map { it.time })
        assertEquals(0.0, hours[0].irradianceWm2, 0.0)
        assertEquals(100.0, hours[0].cloudCoverPercent, 0.0)
        assertEquals(0.0, hours[1].windSpeed10mMs, 0.0)
        assertEquals(2, hours[1].hour)
    }
}