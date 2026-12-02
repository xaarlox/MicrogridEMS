package com.xaarlox.microgrid_ems.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xaarlox.microgrid_ems.domain.logic.SettingsField
import com.xaarlox.microgrid_ems.domain.logic.SettingsInput
import com.xaarlox.microgrid_ems.domain.logic.SettingsValidator
import com.xaarlox.microgrid_ems.domain.logic.ValidationResult
import com.xaarlox.microgrid_ems.domain.model.MicrogridSettings
import com.xaarlox.microgrid_ems.domain.repository.SettingsRepository
import com.xaarlox.microgrid_ems.domain.util.safeCall
import com.xaarlox.microgrid_ems.domain.util.userMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    /** null — settings are still loading */
    val input: SettingsInput? = null,
    val errors: Map<SettingsField, String> = emptyMap(),
    val isSaving: Boolean = false,
    val message: String? = null
)

class SettingsViewModel(private val repository: SettingsRepository) : ViewModel() {

    private val _state = MutableStateFlow(SettingsUiState())
    val state: StateFlow<SettingsUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            safeCall { repository.get() }
                .onSuccess { settings -> _state.update { it.copy(input = SettingsInput.from(settings)) } }
                .onFailure { e ->
                    _state.update {
                        it.copy(
                            input = SettingsInput.from(MicrogridSettings()),
                            message = e.userMessage("Не вдалося завантажити налаштування")
                        )
                    }
                }
        }
    }

    fun onFieldChange(field: SettingsField, value: String) {
        _state.update { state ->
            val input = state.input ?: return@update state
            val updated = when (field) {
                SettingsField.LOCATION_NAME -> input.copy(locationName = value)
                SettingsField.LATITUDE -> input.copy(latitude = value)
                SettingsField.LONGITUDE -> input.copy(longitude = value)
                SettingsField.BASE_LOAD -> input.copy(baseLoadKw = value)
                SettingsField.GRID_LIMIT -> input.copy(gridLimitKw = value)
                SettingsField.SOC_MIN -> input.copy(socMinPercent = value)
                SettingsField.SOC_MAX -> input.copy(socMaxPercent = value)
                SettingsField.LOW_SOC_ALARM -> input.copy(lowSocAlarmPercent = value)
                SettingsField.MINUTES_PER_TICK -> input.copy(minutesPerTick = value)
            }
            state.copy(input = updated, errors = state.errors - field)
        }
    }

    fun onSimulationEnabledChange(enabled: Boolean) {
        _state.update { s ->
            s.input?.let { s.copy(input = it.copy(simulationEnabled = enabled)) } ?: s
        }
    }

    fun resetToDefaults() {
        _state.update {
            it.copy(
                input = SettingsInput.from(MicrogridSettings()),
                errors = emptyMap()
            )
        }
    }

    fun save() {
        val current = _state.value
        val input = current.input ?: return
        if (current.isSaving) return
        when (val result = SettingsValidator.validate(input)) {
            is ValidationResult.Invalid -> _state.update {
                it.copy(errors = result.errors, message = "Виправте помилки у формі")
            }

            is ValidationResult.Valid -> viewModelScope.launch {
                _state.update { it.copy(isSaving = true, errors = emptyMap()) }
                safeCall { repository.update(result.value) }
                    .onSuccess {
                        _state.update {
                            it.copy(
                                isSaving = false,
                                message = "Налаштування збережено"
                            )
                        }
                    }
                    .onFailure { e ->
                        _state.update {
                            it.copy(
                                isSaving = false,
                                message = e.userMessage("Не вдалося зберегти")
                            )
                        }
                    }
            }
        }
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }
}