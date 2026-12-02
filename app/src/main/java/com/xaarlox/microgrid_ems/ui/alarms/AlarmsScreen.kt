package com.xaarlox.microgrid_ems.ui.alarms

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Done
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xaarlox.microgrid_ems.domain.model.Alarm
import com.xaarlox.microgrid_ems.domain.model.AlarmSeverity
import com.xaarlox.microgrid_ems.ui.components.AppScaffold
import com.xaarlox.microgrid_ems.ui.components.EmptyState
import com.xaarlox.microgrid_ems.ui.components.LoadingState
import com.xaarlox.microgrid_ems.ui.components.MessageBanner
import com.xaarlox.microgrid_ems.ui.components.StatusBadge
import com.xaarlox.microgrid_ems.ui.theme.EnergyColors
import com.xaarlox.microgrid_ems.ui.util.formatDateTime

fun AlarmSeverity.color(): Color = when (this) {
    AlarmSeverity.INFO -> EnergyColors.Info
    AlarmSeverity.WARNING -> EnergyColors.Warning
    AlarmSeverity.CRITICAL -> EnergyColors.Critical
}

/** Log of microgrid alarms and fault events */
@Composable
fun AlarmsScreen(viewModel: AlarmsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var confirmClear by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    AppScaffold(
        title = "Журнал тривог",
        snackbarHostState = snackbar,
        actions = {
            IconButton(
                onClick = viewModel::acknowledgeAll,
                enabled = state.unacknowledgedCount > 0
            ) {
                Icon(Icons.Filled.Done, contentDescription = "Підтвердити всі")
            }
            IconButton(onClick = { confirmClear = true }, enabled = state.alarms.isNotEmpty()) {
                Icon(Icons.Filled.Delete, contentDescription = "Очистити журнал")
            }
        }
    ) { modifier ->
        AlarmsContent(
            state = state,
            modifier = modifier,
            onFilterChange = viewModel::onFilterChange,
            onOnlyUnacknowledgedChange = viewModel::onOnlyUnacknowledgedChange,
            onAcknowledge = viewModel::acknowledge
        )
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Очистити журнал?") },
            text = { Text("Усі записи про тривоги буде видалено.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    viewModel.clear()
                }) { Text("Очистити") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Скасувати") } }
        )
    }
}

@Composable
fun AlarmsContent(
    state: AlarmsUiState,
    modifier: Modifier = Modifier,
    onFilterChange: (AlarmSeverity?) -> Unit = {},
    onOnlyUnacknowledgedChange: (Boolean) -> Unit = {},
    onAcknowledge: (Alarm) -> Unit = {}
) {
    if (state.isLoading) {
        LoadingState("Завантаження журналу…", modifier)
        return
    }
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxWidth()
                .testTag("alarms_list"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            state.errorMessage?.let { item { MessageBanner(it) } }
            item {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = state.filter == null,
                        onClick = { onFilterChange(null) },
                        label = { Text("Усі (${state.countBySeverity.values.sum()})") }
                    )
                    AlarmSeverity.entries.reversed().forEach { severity ->
                        FilterChip(
                            selected = state.filter == severity,
                            onClick = { onFilterChange(if (state.filter == severity) null else severity) },
                            label = { Text("${severity.title} (${state.countBySeverity[severity] ?: 0})") }
                        )
                    }
                    FilterChip(
                        selected = state.onlyUnacknowledged,
                        onClick = { onOnlyUnacknowledgedChange(!state.onlyUnacknowledged) },
                        label = { Text("Непідтверджені (${state.unacknowledgedCount})") }
                    )
                }
            }
            if (state.alarms.isEmpty()) {
                item {
                    EmptyState(
                        title = "Тривог немає",
                        text = "Нові події з'являться тут автоматично. Спробуйте змоделювати аварію мережі на головному екрані."
                    )
                }
            }
            items(state.alarms, key = { it.id }) { alarm ->
                AlarmCard(alarm, onAcknowledge = { onAcknowledge(alarm) })
            }
        }
    }
}

@Composable
private fun AlarmCard(alarm: Alarm, onAcknowledge: () -> Unit) {
    val color = alarm.severity.color()
    ElevatedCard(Modifier.fillMaxWidth()) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(
                Modifier
                    .width(6.dp)
                    .fillMaxHeight()
                    .background(if (alarm.acknowledged) color.copy(alpha = 0.3f) else color)
            )
            Column(
                Modifier
                    .weight(1f)
                    .padding(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        alarm.type.title,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    StatusBadge(alarm.severity.title, color)
                }
                Text(alarm.message, style = MaterialTheme.typography.bodyMedium)
                Text(
                    formatDateTime(alarm.timestamp) + if (alarm.acknowledged) " · підтверджено" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (!alarm.acknowledged) {
                IconButton(
                    onClick = onAcknowledge,
                    modifier = Modifier.align(Alignment.CenterVertically)
                ) {
                    Icon(Icons.Filled.Done, contentDescription = "Підтвердити тривогу")
                }
            }
        }
    }
}