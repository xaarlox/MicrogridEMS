package com.xaarlox.microgrid_ems.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xaarlox.microgrid_ems.domain.model.FaultState
import com.xaarlox.microgrid_ems.domain.model.InstalledCapacity
import com.xaarlox.microgrid_ems.domain.model.MicrogridSnapshot
import com.xaarlox.microgrid_ems.domain.repository.AlarmRepository
import com.xaarlox.microgrid_ems.domain.simulation.MicrogridMonitor
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class DashboardUiState(
    val snapshot: MicrogridSnapshot? = null,
    val history: List<MicrogridSnapshot> = emptyList(),
    val faults: FaultState = FaultState(),
    val capacity: InstalledCapacity = InstalledCapacity(),
    val unacknowledgedAlarms: Int = 0,
    val errorMessage: String? = null
) {
    val isLoading: Boolean get() = snapshot == null && errorMessage == null
}

/**
 * ViewModel of the main monitoring screen.
 * Combines several flows (current state, history, fault scenarios,
 * installed capacity, unacknowledged alarm count) into a single UI state
 */
class DashboardViewModel(
    private val monitor: MicrogridMonitor, alarmRepository: AlarmRepository
) : ViewModel() {

    private val alarmsAndError = combine(
        alarmRepository.observeUnacknowledgedCount(), monitor.lastError
    ) { count, error -> count to error }

    val uiState: StateFlow<DashboardUiState> = combine(
        monitor.latest, monitor.history, monitor.faults, monitor.capacity, alarmsAndError
    ) { latest, history, faults, capacity, (alarms, error) ->
        DashboardUiState(
            snapshot = latest,
            history = history,
            faults = faults,
            capacity = capacity,
            unacknowledgedAlarms = alarms,
            errorMessage = error
        )
    }.catch { e -> emit(DashboardUiState(errorMessage = "Помилка моніторингу: ${e.message}")) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, DashboardUiState())

    fun setGridOutage(enabled: Boolean) = monitor.updateFaults { it.copy(gridOutage = enabled) }
    fun setPeakLoad(enabled: Boolean) = monitor.updateFaults { it.copy(peakLoad = enabled) }
    fun setHeavyClouds(enabled: Boolean) = monitor.updateFaults { it.copy(heavyClouds = enabled) }
    fun setWindCalm(enabled: Boolean) = monitor.updateFaults { it.copy(windCalm = enabled) }
    fun resetFaults() = monitor.updateFaults { FaultState() }
}