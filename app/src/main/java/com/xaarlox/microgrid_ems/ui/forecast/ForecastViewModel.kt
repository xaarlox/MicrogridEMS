package com.xaarlox.microgrid_ems.ui.forecast

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xaarlox.microgrid_ems.domain.logic.ForecastEstimator
import com.xaarlox.microgrid_ems.domain.model.DailyForecast
import com.xaarlox.microgrid_ems.domain.model.DataOrigin
import com.xaarlox.microgrid_ems.domain.model.ForecastResult
import com.xaarlox.microgrid_ems.domain.model.InstalledCapacity
import com.xaarlox.microgrid_ems.domain.model.MicrogridSettings
import com.xaarlox.microgrid_ems.domain.model.WeatherForecast
import com.xaarlox.microgrid_ems.domain.repository.ForecastRepository
import com.xaarlox.microgrid_ems.domain.repository.SettingsRepository
import com.xaarlox.microgrid_ems.domain.repository.SourceRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ForecastUiState(
    val isLoading: Boolean = false,
    val locationName: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val days: List<DailyForecast> = emptyList(),
    val selectedDayIndex: Int = 0,
    val capacity: InstalledCapacity = InstalledCapacity(),
    val fetchedAt: Long? = null,
    val origin: DataOrigin? = null,
    /** Stale cached data is shown because the refresh failed */
    val isStale: Boolean = false,
    val errorMessage: String? = null
) {
    val selectedDay: DailyForecast? get() = days.getOrNull(selectedDayIndex)
    val totalKwh: Double get() = days.sumOf { it.totalKwh }
}

/**
 * Generation forecast ViewModel.
 *  - Automatically loads a new forecast when the coordinates in settings change.
 *  - Recalculates generation when the asset registry changes, without calling the API again.
 */
class ForecastViewModel(
    private val forecastRepository: ForecastRepository,
    settingsRepository: SettingsRepository,
    sourceRepository: SourceRepository
) : ViewModel() {

    private val _state = MutableStateFlow(ForecastUiState(isLoading = true))
    val uiState: StateFlow<ForecastUiState> = _state.asStateFlow()

    private val weather = MutableStateFlow<WeatherForecast?>(null)
    private var currentSettings: MicrogridSettings? = null
    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            settingsRepository.settings
                .distinctUntilChangedBy { Triple(it.latitude, it.longitude, it.locationName) }
                .collect { settings ->
                    currentSettings = settings
                    _state.update {
                        it.copy(
                            locationName = settings.locationName,
                            latitude = settings.latitude,
                            longitude = settings.longitude
                        )
                    }
                    load(forceRefresh = false)
                }
        }
        viewModelScope.launch {
            combine(
                weather.filterNotNull(),
                sourceRepository.observeSources()
            ) { forecast, sources ->
                val capacity = InstalledCapacity.from(sources)
                capacity to ForecastEstimator.estimate(forecast.hours, capacity)
            }.collect { (capacity, days) ->
                _state.update {
                    it.copy(
                        days = days,
                        capacity = capacity,
                        selectedDayIndex = it.selectedDayIndex.coerceIn(
                            0,
                            (days.size - 1).coerceAtLeast(0)
                        )
                    )
                }
            }
        }
    }

    fun refresh() = load(forceRefresh = true)

    fun selectDay(index: Int) = _state.update {
        it.copy(selectedDayIndex = index.coerceIn(0, (it.days.size - 1).coerceAtLeast(0)))
    }

    fun dismissError() = _state.update { it.copy(errorMessage = null) }

    private fun load(forceRefresh: Boolean) {
        val settings = currentSettings ?: return
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _state.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = forecastRepository.getForecast(
                settings.latitude,
                settings.longitude,
                forceRefresh
            )) {
                is ForecastResult.Success -> {
                    weather.value = result.forecast
                    _state.update {
                        it.copy(
                            isLoading = false,
                            fetchedAt = result.forecast.fetchedAt,
                            origin = result.origin,
                            isStale = false,
                            errorMessage = null
                        )
                    }
                }

                is ForecastResult.Failure -> {
                    result.fallback?.let { weather.value = it }
                    _state.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = result.error.message,
                            isStale = result.fallback != null,
                            fetchedAt = result.fallback?.fetchedAt ?: it.fetchedAt,
                            origin = if (result.fallback != null) DataOrigin.CACHE else it.origin
                        )
                    }
                }
            }
        }
    }
}