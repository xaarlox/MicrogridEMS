package com.xaarlox.microgrid_ems.ui.analytics

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xaarlox.microgrid_ems.domain.logic.EnergyAnalytics
import com.xaarlox.microgrid_ems.domain.model.EnergyBucket
import com.xaarlox.microgrid_ems.domain.model.EnergySummary
import com.xaarlox.microgrid_ems.domain.repository.ReadingRepository
import com.xaarlox.microgrid_ems.domain.util.safeCall
import com.xaarlox.microgrid_ems.domain.util.userMessage
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Analysis period (simulated time) and chart aggregation step */
enum class AnalyticsPeriod(val title: String, val windowMillis: Long, val bucketMinutes: Int) {
    HOURS_6("6 год", 6 * HOUR, 30),
    DAY("Доба", 24 * HOUR, 60),
    WEEK("Тиждень", 7 * 24 * HOUR, 360)
}

private const val HOUR = 60 * 60 * 1000L

data class AnalyticsUiState(
    val isLoading: Boolean = true,
    val period: AnalyticsPeriod = AnalyticsPeriod.DAY,
    val summary: EnergySummary = EnergySummary(),
    val buckets: List<EnergyBucket> = emptyList(),
    val errorMessage: String? = null
) {
    val isEmpty: Boolean get() = !isLoading && summary.readingsCount == 0
}

/**
 * Energy analytics ViewModel. Calculations run on [computeDispatcher]
 * to avoid blocking the main thread when there are many readings
 */
@OptIn(ExperimentalCoroutinesApi::class)
class AnalyticsViewModel(
    private val readingRepository: ReadingRepository,
    computeDispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {

    private val period = MutableStateFlow(AnalyticsPeriod.DAY)

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val uiState: StateFlow<AnalyticsUiState> = period
        .flatMapLatest { p ->
            readingRepository.observeWindow(p.windowMillis)
                .map { readings ->
                    AnalyticsUiState(
                        isLoading = false,
                        period = p,
                        summary = EnergyAnalytics.summarize(readings),
                        buckets = EnergyAnalytics.aggregate(readings, p.bucketMinutes)
                    )
                }
                .flowOn(computeDispatcher)
                .onStart { emit(AnalyticsUiState(isLoading = true, period = p)) }
        }
        .catch { e ->
            emit(
                AnalyticsUiState(
                    isLoading = false,
                    errorMessage = e.userMessage("Помилка аналітики")
                )
            )
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AnalyticsUiState())

    fun selectPeriod(newPeriod: AnalyticsPeriod) {
        period.value = newPeriod
    }

    fun clearHistory() {
        viewModelScope.launch {
            safeCall { readingRepository.clear() }
                .onSuccess { _message.value = "Історію вимірювань очищено" }
                .onFailure { _message.value = it.userMessage("Не вдалося очистити історію") }
        }
    }

    fun consumeMessage() {
        _message.value = null
    }
}