package com.xaarlox.microgrid_ems.ui.sources

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xaarlox.microgrid_ems.domain.logic.SourceField
import com.xaarlox.microgrid_ems.domain.logic.SourceValidator
import com.xaarlox.microgrid_ems.domain.logic.ValidationResult
import com.xaarlox.microgrid_ems.domain.model.SourceType
import com.xaarlox.microgrid_ems.domain.repository.SourceRepository
import com.xaarlox.microgrid_ems.domain.util.safeCall
import com.xaarlox.microgrid_ems.domain.util.userMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SourceFormState(
    val id: Long = 0,
    val createdAt: Long = 0,
    val name: String = "",
    val type: SourceType = SourceType.SOLAR,
    val ratedPower: String = "",
    val capacity: String = "",
    val isActive: Boolean = true,
    val errors: Map<SourceField, String> = emptyMap(),
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    /** The form was saved/deleted successfully — the screen should close */
    val isFinished: Boolean = false,
    val errorMessage: String? = null
) {
    val isNew: Boolean get() = id == 0L
    val showCapacity: Boolean get() = type == SourceType.BATTERY
}

/**
 * ViewModel of the energy asset create/edit form.
 * @param sourceId id of the asset to edit, or null for a new one
 */
class SourceEditViewModel(
    private val sourceId: Long?,
    private val repository: SourceRepository
) : ViewModel() {

    private val _state = MutableStateFlow(SourceFormState(isLoading = sourceId != null))
    val state: StateFlow<SourceFormState> = _state.asStateFlow()

    init {
        if (sourceId != null) load(sourceId)
    }

    private fun load(id: Long) {
        viewModelScope.launch {
            safeCall { repository.getSource(id) }
                .onSuccess { source ->
                    if (source == null) {
                        _state.update {
                            it.copy(
                                isLoading = false,
                                errorMessage = "Об'єкт не знайдено"
                            )
                        }
                    } else {
                        _state.value = SourceFormState(
                            id = source.id,
                            createdAt = source.createdAt,
                            name = source.name,
                            type = source.type,
                            ratedPower = source.ratedPowerKw.toPlainString(),
                            capacity = if (source.type == SourceType.BATTERY) source.capacityKwh.toPlainString() else "",
                            isActive = source.isActive
                        )
                    }
                }
                .onFailure { e ->
                    _state.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = e.userMessage("Помилка завантаження")
                        )
                    }
                }
        }
    }

    fun onNameChange(value: String) =
        _state.update { it.copy(name = value, errors = it.errors - SourceField.NAME) }

    fun onRatedPowerChange(value: String) =
        _state.update { it.copy(ratedPower = value, errors = it.errors - SourceField.RATED_POWER) }

    fun onCapacityChange(value: String) =
        _state.update { it.copy(capacity = value, errors = it.errors - SourceField.CAPACITY) }

    fun onActiveChange(value: Boolean) = _state.update { it.copy(isActive = value) }
    fun onTypeChange(type: SourceType) =
        _state.update { it.copy(type = type, errors = it.errors - SourceField.CAPACITY) }

    fun dismissError() = _state.update { it.copy(errorMessage = null) }

    fun save() {
        val form = _state.value
        if (form.isSaving || form.isLoading) return

        val result = SourceValidator.validate(
            id = form.id,
            name = form.name,
            type = form.type,
            ratedPowerText = form.ratedPower,
            capacityText = form.capacity,
            isActive = form.isActive,
            createdAt = form.createdAt
        )
        when (result) {
            is ValidationResult.Invalid -> _state.update { it.copy(errors = result.errors) }
            is ValidationResult.Valid -> viewModelScope.launch {
                _state.update { it.copy(isSaving = true, errors = emptyMap()) }
                safeCall { repository.save(result.value) }
                    .onSuccess { _state.update { it.copy(isSaving = false, isFinished = true) } }
                    .onFailure { e ->
                        _state.update {
                            it.copy(
                                isSaving = false,
                                errorMessage = e.userMessage("Не вдалося зберегти")
                            )
                        }
                    }
            }
        }
    }

    fun delete() {
        val form = _state.value
        if (form.isNew || form.isSaving) return
        viewModelScope.launch {
            _state.update { it.copy(isSaving = true) }
            safeCall { repository.delete(form.id) }
                .onSuccess { _state.update { it.copy(isSaving = false, isFinished = true) } }
                .onFailure { e ->
                    _state.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = e.userMessage("Не вдалося видалити")
                        )
                    }
                }
        }
    }
}

/** 50.0 -> "50", 12.5 -> "12.5" */
private fun Double.toPlainString(): String =
    if (this % 1.0 == 0.0) toLong().toString() else toString()