package com.xaarlox.microgrid_ems.ui

import com.xaarlox.microgrid_ems.domain.model.DataOrigin
import com.xaarlox.microgrid_ems.domain.model.EnergySource
import com.xaarlox.microgrid_ems.domain.model.ForecastError
import com.xaarlox.microgrid_ems.domain.model.ForecastResult
import com.xaarlox.microgrid_ems.domain.model.MicrogridSettings
import com.xaarlox.microgrid_ems.domain.model.SourceType
import com.xaarlox.microgrid_ems.domain.model.WeatherForecast
import com.xaarlox.microgrid_ems.domain.model.WeatherHour
import com.xaarlox.microgrid_ems.testutil.FakeForecastRepository
import com.xaarlox.microgrid_ems.testutil.FakeSettingsRepository
import com.xaarlox.microgrid_ems.testutil.FakeSourceRepository
import com.xaarlox.microgrid_ems.testutil.MainDispatcherRule
import com.xaarlox.microgrid_ems.ui.forecast.ForecastViewModel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class ForecastViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val forecast = WeatherForecast(
        latitude = 50.45,
        longitude = 30.52,
        fetchedAt = 123L,
        hours = listOf("2026-12-02", "2026-12-03").flatMap { date ->
            (0 until 24).map { h ->
                WeatherHour(
                    time = "${date}T${h.toString().padStart(2, '0')}:00",
                    temperatureC = 0.0,
                    irradianceWm2 = if (h in 9..15) 300.0 else 0.0,
                    windSpeed10mMs = 7.0,
                    cloudCoverPercent = 60.0
                )
            }
        }
    )

    private val settings = FakeSettingsRepository(
        MicrogridSettings(
            locationName = "Київ",
            latitude = 50.45,
            longitude = 30.52
        )
    )
    private val sources = FakeSourceRepository(
        listOf(
            EnergySource(1, "СЕС", SourceType.SOLAR, 50.0),
            EnergySource(2, "ВЕУ", SourceType.WIND, 25.0)
        )
    )

    @Test
    fun `loads forecast for configured location on start`() {
        val repo = FakeForecastRepository(ForecastResult.Success(forecast, DataOrigin.NETWORK))
        val vm = ForecastViewModel(repo, settings, sources)

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertEquals(listOf(Triple(50.45, 30.52, false)), repo.calls)
        assertEquals(2, state.days.size)
        assertTrue(state.days.all { it.pvKwh > 0 && it.windKwh > 0 })
        assertEquals("Київ", state.locationName)
        assertEquals(DataOrigin.NETWORK, state.origin)
        assertNull(state.errorMessage)
    }

    @Test
    fun `failure with cached fallback shows stale data`() {
        val repo =
            FakeForecastRepository(ForecastResult.Failure(ForecastError.NO_CONNECTION, forecast))
        val vm = ForecastViewModel(repo, settings, sources)

        val state = vm.uiState.value
        assertTrue(state.isStale)
        assertEquals(ForecastError.NO_CONNECTION.message, state.errorMessage)
        assertEquals(2, state.days.size)
        assertEquals(DataOrigin.CACHE, state.origin)
    }

    @Test
    fun `failure without cache shows error and no days`() {
        val repo = FakeForecastRepository(ForecastResult.Failure(ForecastError.SERVER, null))
        val vm = ForecastViewModel(repo, settings, sources)

        val state = vm.uiState.value
        assertFalse(state.isLoading)
        assertTrue(state.days.isEmpty())
        assertEquals(ForecastError.SERVER.message, state.errorMessage)
    }

    @Test
    fun `refresh forces network request`() {
        val repo = FakeForecastRepository(ForecastResult.Success(forecast, DataOrigin.CACHE))
        val vm = ForecastViewModel(repo, settings, sources)
        vm.refresh()
        assertEquals(listOf(false, true), repo.calls.map { it.third })
    }

    @Test
    fun `capacity change recalculates without new request`() = runTest {
        val repo = FakeForecastRepository(ForecastResult.Success(forecast, DataOrigin.NETWORK))
        val vm = ForecastViewModel(repo, settings, sources)
        val before = vm.uiState.value.days.first().pvKwh

        sources.setActive(1, false)

        assertEquals(1, repo.calls.size)
        assertEquals(0.0, vm.uiState.value.days.first().pvKwh, 0.0)
        assertTrue(before > 0)
    }

    @Test
    fun `location change triggers reload`() = runTest {
        val repo = FakeForecastRepository(ForecastResult.Success(forecast, DataOrigin.NETWORK))
        ForecastViewModel(repo, settings, sources)
        settings.update(
            settings.get().copy(locationName = "Львів", latitude = 49.84, longitude = 24.03)
        )
        assertEquals(Triple(49.84, 24.03, false), repo.calls.last())
    }

    @Test
    fun `selected day index is clamped`() {
        val repo = FakeForecastRepository(ForecastResult.Success(forecast, DataOrigin.NETWORK))
        val vm = ForecastViewModel(repo, settings, sources)
        vm.selectDay(1)
        assertEquals("2026-12-03", vm.uiState.value.selectedDay?.date)
        vm.selectDay(10)
        assertEquals(1, vm.uiState.value.selectedDayIndex)
    }
}