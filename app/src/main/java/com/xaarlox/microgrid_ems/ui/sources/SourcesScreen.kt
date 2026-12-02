package com.xaarlox.microgrid_ems.ui.sources

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xaarlox.microgrid_ems.domain.logic.SourceSort
import com.xaarlox.microgrid_ems.domain.model.EnergySource
import com.xaarlox.microgrid_ems.domain.model.SourceType
import com.xaarlox.microgrid_ems.ui.components.AppScaffold
import com.xaarlox.microgrid_ems.ui.components.EmptyState
import com.xaarlox.microgrid_ems.ui.components.LoadingState
import com.xaarlox.microgrid_ems.ui.components.MessageBanner
import com.xaarlox.microgrid_ems.ui.components.SectionCard
import com.xaarlox.microgrid_ems.ui.components.StatusBadge
import com.xaarlox.microgrid_ems.ui.theme.EnergyColors
import com.xaarlox.microgrid_ems.ui.util.formatKw
import com.xaarlox.microgrid_ems.ui.util.formatKwh

fun SourceType.color(): Color = when (this) {
    SourceType.SOLAR -> EnergyColors.Solar
    SourceType.WIND -> EnergyColors.Wind
    SourceType.BATTERY -> EnergyColors.Battery
}

/** Microgrid energy asset registry screen */
@Composable
fun SourcesScreen(
    viewModel: SourcesViewModel,
    onAddSource: () -> Unit,
    onEditSource: (Long) -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var pendingDelete by remember { mutableStateOf<EnergySource?>(null) }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    AppScaffold(
        title = "Реєстр енергооб'єктів",
        snackbarHostState = snackbar,
        floatingActionButton = {
            FloatingActionButton(onClick = onAddSource) {
                Icon(Icons.Filled.Add, contentDescription = "Додати об'єкт")
            }
        }
    ) { modifier ->
        SourcesContent(
            state = state,
            modifier = modifier,
            onSearchChange = viewModel::onSearchChange,
            onTypeFilterChange = viewModel::onTypeFilterChange,
            onOnlyActiveChange = viewModel::onOnlyActiveChange,
            onSortChange = viewModel::onSortChange,
            onToggleActive = viewModel::toggleActive,
            onEdit = { onEditSource(it.id) },
            onDelete = { pendingDelete = it }
        )
    }

    pendingDelete?.let { source ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("Видалити об'єкт?") },
            text = { Text("«${source.name}» буде видалено з реєстру. Дію не можна скасувати.") },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.delete(source)
                    pendingDelete = null
                }) { Text("Видалити") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Скасувати") } }
        )
    }
}

@Composable
fun SourcesContent(
    state: SourcesUiState,
    modifier: Modifier = Modifier,
    onSearchChange: (String) -> Unit = {},
    onTypeFilterChange: (SourceType?) -> Unit = {},
    onOnlyActiveChange: (Boolean) -> Unit = {},
    onSortChange: (SourceSort) -> Unit = {},
    onToggleActive: (EnergySource) -> Unit = {},
    onEdit: (EnergySource) -> Unit = {},
    onDelete: (EnergySource) -> Unit = {}
) {
    if (state.isLoading) {
        LoadingState("Завантаження реєстру…", modifier)
        return
    }
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxWidth()
                .testTag("sources_list"),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            state.errorMessage?.let { item { MessageBanner(it) } }
            item { CapacitySummary(state) }
            item {
                SearchAndFilters(
                    state = state,
                    onSearchChange = onSearchChange,
                    onTypeFilterChange = onTypeFilterChange,
                    onOnlyActiveChange = onOnlyActiveChange,
                    onSortChange = onSortChange
                )
            }
            if (state.items.isEmpty()) {
                item {
                    EmptyState(
                        title = if (state.totalCount == 0) "Реєстр порожній" else "Нічого не знайдено",
                        text = if (state.totalCount == 0) "Додайте СЕС, ВЕУ або накопичувач кнопкою «+»"
                        else "Змініть умови пошуку або фільтри"
                    )
                }
            }
            items(state.items, key = { it.id }) { source ->
                SourceCard(
                    source = source,
                    onToggleActive = { onToggleActive(source) },
                    onEdit = { onEdit(source) },
                    onDelete = { onDelete(source) }
                )
            }
        }
    }
}

@Composable
private fun CapacitySummary(state: SourcesUiState) {
    val c = state.capacity
    SectionCard("Встановлена потужність (активні)") {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            StatusBadge("СЕС ${formatKw(c.solarKw)}", EnergyColors.Solar)
            StatusBadge("ВЕУ ${formatKw(c.windKw)}", EnergyColors.Wind)
            StatusBadge(
                "BESS ${formatKw(c.batteryPowerKw)} / ${formatKwh(c.batteryCapacityKwh)}",
                EnergyColors.Battery
            )
        }
    }
}

@Composable
private fun SearchAndFilters(
    state: SourcesUiState,
    onSearchChange: (String) -> Unit,
    onTypeFilterChange: (SourceType?) -> Unit,
    onOnlyActiveChange: (Boolean) -> Unit,
    onSortChange: (SourceSort) -> Unit
) {
    var sortMenuExpanded by remember { mutableStateOf(false) }
    Column {
        OutlinedTextField(
            value = state.query.search,
            onValueChange = onSearchChange,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("search_field"),
            singleLine = true,
            label = { Text("Пошук за назвою або типом") },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (state.query.search.isNotEmpty()) {
                    IconButton(onClick = { onSearchChange("") }) {
                        Icon(Icons.Filled.Clear, contentDescription = "Очистити пошук")
                    }
                }
            }
        )
        FlowRow(
            modifier = Modifier.padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = state.query.type == null,
                onClick = { onTypeFilterChange(null) },
                label = { Text("Усі") }
            )
            SourceType.entries.forEach { type ->
                FilterChip(
                    selected = state.query.type == type,
                    onClick = { onTypeFilterChange(if (state.query.type == type) null else type) },
                    label = { Text(type.shortTitle) }
                )
            }
            FilterChip(
                selected = state.query.onlyActive,
                onClick = { onOnlyActiveChange(!state.query.onlyActive) },
                label = { Text("Лише активні") }
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Знайдено: ${state.items.size} з ${state.totalCount}",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f)
            )
            Box {
                TextButton(onClick = {
                    sortMenuExpanded = true
                }) { Text("Сортування: ${state.query.sort.title}") }
                DropdownMenu(
                    expanded = sortMenuExpanded,
                    onDismissRequest = { sortMenuExpanded = false }) {
                    SourceSort.entries.forEach { sort ->
                        DropdownMenuItem(
                            text = { Text(sort.title) },
                            onClick = {
                                onSortChange(sort)
                                sortMenuExpanded = false
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SourceCard(
    source: EnergySource,
    onToggleActive: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    ElevatedCard(Modifier
        .fillMaxWidth()
        .clickable(onClick = onEdit)) {
        Row(
            Modifier.padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    source.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StatusBadge(
                        source.type.shortTitle,
                        if (source.isActive) source.type.color() else Color.Gray
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (source.type == SourceType.BATTERY) "${formatKw(source.ratedPowerKw)} · ${
                            formatKwh(
                                source.capacityKwh
                            )
                        }"
                        else formatKw(source.ratedPowerKw),
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
                Text(
                    if (source.isActive) "В роботі" else "Виведено з роботи",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (source.isActive) EnergyColors.Ok else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = source.isActive, onCheckedChange = { onToggleActive() })
            IconButton(onClick = onDelete) {
                Icon(Icons.Filled.Delete, contentDescription = "Видалити ${source.name}")
            }
        }
    }
}