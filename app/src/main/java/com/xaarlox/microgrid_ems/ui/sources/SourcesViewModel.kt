package com.xaarlox.microgrid_ems.ui.sources

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.xaarlox.microgrid_ems.domain.logic.SourceListQuery
import com.xaarlox.microgrid_ems.domain.logic.SourceSort
import com.xaarlox.microgrid_ems.domain.model.EnergySource
import com.xaarlox.microgrid_ems.domain.model.InstalledCapacity
import com.xaarlox.microgrid_ems.domain.model.SourceType
import com.xaarlox.microgrid_ems.domain.repository.SourceRepository
import com.xaarlox.microgrid_ems.domain.util.safeCall
import com.xaarlox.microgrid_ems.domain.util.userMessage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SourcesUiState(
    val isLoading: Boolean = true,
    val items: List<EnergySource> = emptyList(),
    val totalCount: Int = 0,
    val query: SourceListQuery = SourceListQuery(),
    val capacity: InstalledCapacity = InstalledCapacity(),
    val errorMessage: String? = null
)

/**
 * Energy asset registry ViewModel: search, filtering by type/activity, sorting,
 * enabling/disabling and deleting assets
 */
class SourcesViewModel(private val repository: SourceRepository) : ViewModel() {

    private val query = MutableStateFlow(SourceListQuery())

    private val _message = MutableStateFlow<String?>(null)

    /** One-off messages for the Snackbar */
    val message: StateFlow<String?> = _message.asStateFlow()

    val uiState: StateFlow<SourcesUiState> =
        combine(repository.observeSources(), query) { sources, q ->
            SourcesUiState(
                isLoading = false,
                items = q.apply(sources),
                totalCount = sources.size,
                query = q,
                capacity = InstalledCapacity.from(sources)
            )
        }
            .catch { e ->
                emit(
                    SourcesUiState(
                        isLoading = false,
                        errorMessage = e.userMessage("Не вдалося завантажити реєстр")
                    )
                )
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, SourcesUiState())

    fun onSearchChange(text: String) = query.update { it.copy(search = text) }
    fun onTypeFilterChange(type: SourceType?) = query.update { it.copy(type = type) }
    fun onSortChange(sort: SourceSort) = query.update { it.copy(sort = sort) }
    fun onOnlyActiveChange(onlyActive: Boolean) = query.update { it.copy(onlyActive = onlyActive) }

    fun toggleActive(source: EnergySource) {
        viewModelScope.launch {
            safeCall { repository.setActive(source.id, !source.isActive) }
                .onSuccess {
                    _message.value = if (source.isActive) "«${source.name}» виведено з роботи"
                    else "«${source.name}» введено в роботу"
                }
                .onFailure { _message.value = it.userMessage("Не вдалося змінити стан") }
        }
    }

    fun delete(source: EnergySource) {
        viewModelScope.launch {
            safeCall { repository.delete(source.id) }
                .onSuccess { _message.value = "«${source.name}» видалено з реєстру" }
                .onFailure { _message.value = it.userMessage("Не вдалося видалити") }
        }
    }

    fun consumeMessage() {
        _message.value = null
    }
}