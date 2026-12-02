package com.xaarlox.microgrid_ems.ui.alarms

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xaarlox.microgrid_ems.domain.model.Alarm
import com.xaarlox.microgrid_ems.domain.model.AlarmSeverity
import com.xaarlox.microgrid_ems.domain.repository.AlarmRepository
import com.xaarlox.microgrid_ems.domain.util.safeCall
import com.xaarlox.microgrid_ems.domain.util.userMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AlarmsUiState(
    val isLoading: Boolean = true,
    val alarms: List<Alarm> = emptyList(),
    val filter: AlarmSeverity? = null,
    val onlyUnacknowledged: Boolean = false,
    val unacknowledgedCount: Int = 0,
    val countBySeverity: Map<AlarmSeverity, Int> = emptyMap(),
    val errorMessage: String? = null
)

private data class AlarmFilter(
    val severity: AlarmSeverity? = null,
    val onlyUnacknowledged: Boolean = false
)

/**
 * Alarm log ViewModel: filtering by severity, acknowledging and clearing events
 */
class AlarmsViewModel(private val repository: AlarmRepository) : ViewModel() {

    private val filter = MutableStateFlow(AlarmFilter())

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    val uiState: StateFlow<AlarmsUiState> =
        combine(repository.observeAlarms(), filter) { alarms, f ->
            AlarmsUiState(
                isLoading = false,
                alarms = alarms.filter {
                    (f.severity == null || it.severity == f.severity) && (!f.onlyUnacknowledged || !it.acknowledged)
                },
                filter = f.severity,
                onlyUnacknowledged = f.onlyUnacknowledged,
                unacknowledgedCount = alarms.count { !it.acknowledged },
                countBySeverity = alarms.groupingBy { it.severity }.eachCount()
            )
        }
            .catch { e ->
                emit(
                    AlarmsUiState(
                        isLoading = false,
                        errorMessage = e.userMessage("Не вдалося завантажити журнал")
                    )
                )
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, AlarmsUiState())

    fun onFilterChange(severity: AlarmSeverity?) {
        filter.value = filter.value.copy(severity = severity)
    }

    fun onOnlyUnacknowledgedChange(value: Boolean) {
        filter.value = filter.value.copy(onlyUnacknowledged = value)
    }

    fun acknowledge(alarm: Alarm) =
        launchAction("Не вдалося підтвердити") { repository.acknowledge(alarm.id) }

    fun acknowledgeAll() = launchAction("Не вдалося підтвердити") {
        repository.acknowledgeAll()
        _message.value = "Усі тривоги підтверджено"
    }

    fun clear() = launchAction("Не вдалося очистити журнал") {
        repository.clear()
        _message.value = "Журнал тривог очищено"
    }

    fun consumeMessage() {
        _message.value = null
    }

    private fun launchAction(errorPrefix: String, action: suspend () -> Unit) {
        viewModelScope.launch {
            safeCall { action() }.onFailure { _message.value = it.userMessage(errorPrefix) }
        }
    }
}