package com.xaarlox.microgrid_ems.ui.analytics

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xaarlox.microgrid_ems.domain.model.EnergySummary
import com.xaarlox.microgrid_ems.ui.components.AdaptiveGrid
import com.xaarlox.microgrid_ems.ui.components.AppScaffold
import com.xaarlox.microgrid_ems.ui.components.BarChart
import com.xaarlox.microgrid_ems.ui.components.CenteredContent
import com.xaarlox.microgrid_ems.ui.components.ChartSeries
import com.xaarlox.microgrid_ems.ui.components.EmptyState
import com.xaarlox.microgrid_ems.ui.components.LoadingState
import com.xaarlox.microgrid_ems.ui.components.MessageBanner
import com.xaarlox.microgrid_ems.ui.components.MetricCard
import com.xaarlox.microgrid_ems.ui.components.SectionCard
import com.xaarlox.microgrid_ems.ui.theme.EnergyColors
import com.xaarlox.microgrid_ems.ui.util.formatDayTime
import com.xaarlox.microgrid_ems.ui.util.formatKg
import com.xaarlox.microgrid_ems.ui.util.formatKw
import com.xaarlox.microgrid_ems.ui.util.formatKwh
import com.xaarlox.microgrid_ems.ui.util.formatPercent

/** Energy analytics over the measurement history (Room) */
@Composable
fun AnalyticsScreen(viewModel: AnalyticsViewModel) {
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
        title = "Енергетична аналітика",
        snackbarHostState = snackbar,
        actions = {
            IconButton(onClick = { confirmClear = true }) {
                Icon(Icons.Filled.Delete, contentDescription = "Очистити історію")
            }
        }
    ) { modifier ->
        AnalyticsContent(state, modifier, onSelectPeriod = viewModel::selectPeriod)
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Очистити історію?") },
            text = { Text("Усі збережені вимірювання буде видалено. Аналітика почне накопичуватися заново.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    viewModel.clearHistory()
                }) { Text("Очистити") }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Скасувати") } }
        )
    }
}

@Composable
fun AnalyticsContent(
    state: AnalyticsUiState,
    modifier: Modifier = Modifier,
    onSelectPeriod: (AnalyticsPeriod) -> Unit = {}
) {
    CenteredContent(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AnalyticsPeriod.entries.forEach { period ->
                FilterChip(
                    selected = state.period == period,
                    onClick = { onSelectPeriod(period) },
                    label = { Text(period.title) }
                )
            }
        }
        state.errorMessage?.let { MessageBanner(it) }

        when {
            state.isLoading -> LoadingState("Розрахунок показників…")
            state.isEmpty -> EmptyState(
                title = "Немає даних",
                text = "Історія вимірювань накопичується під час роботи моніторингу."
            )

            else -> {
                Text(
                    "Період модельного часу, вимірювань: ${state.summary.readingsCount}" +
                            (state.buckets.firstOrNull()
                                ?.let { " · з ${formatDayTime(it.startTimestamp)}" } ?: ""),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                SummaryGrid(state.summary)
                Spacer(Modifier.height(12.dp))
                SectionCard("Генерація та споживання") {
                    BarChart(
                        series = listOf(
                            ChartSeries(
                                "Генерація ВДЕ",
                                EnergyColors.Ok,
                                state.buckets.map { it.generationKwh }),
                            ChartSeries(
                                "Споживання",
                                EnergyColors.Load,
                                state.buckets.map { it.loadKwh })
                        ),
                        startLabel = state.buckets.firstOrNull()
                            ?.let { formatDayTime(it.startTimestamp) },
                        endLabel = state.buckets.lastOrNull()
                            ?.let { formatDayTime(it.startTimestamp) }
                    )
                }
                Spacer(Modifier.height(12.dp))
                SectionCard("Обмін з мережею") {
                    BarChart(
                        series = listOf(
                            ChartSeries(
                                "Імпорт",
                                EnergyColors.Grid,
                                state.buckets.map { it.importKwh }),
                            ChartSeries(
                                "Експорт",
                                EnergyColors.Wind,
                                state.buckets.map { it.exportKwh })
                        ),
                        chartHeight = 140.dp
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
        }
    }
}

@Composable
private fun SummaryGrid(s: EnergySummary) {
    val metrics: List<Triple<String, String, Color>> = listOf(
        Triple("Генерація СЕС", formatKwh(s.pvKwh), EnergyColors.Solar),
        Triple("Генерація ВЕУ", formatKwh(s.windKwh), EnergyColors.Wind),
        Triple("Споживання", formatKwh(s.loadKwh), EnergyColors.Load),
        Triple("Самозабезпечення", formatPercent(s.selfSufficiencyPercent), EnergyColors.Ok),
        Triple("Власне споживання ВДЕ", formatPercent(s.selfConsumptionPercent), EnergyColors.Ok),
        Triple("Імпорт з мережі", formatKwh(s.importKwh), EnergyColors.Grid),
        Triple("Експорт у мережу", formatKwh(s.exportKwh), EnergyColors.Grid),
        Triple("Розряд BESS", formatKwh(s.dischargeKwh), EnergyColors.Battery),
        Triple("Середній SoC", formatPercent(s.averageSocPercent), EnergyColors.Battery),
        Triple("Пікове навантаження", formatKw(s.peakLoadKw), EnergyColors.Load),
        Triple("Уникнуто CO₂", formatKg(s.co2AvoidedKg), EnergyColors.Ok),
        Triple(
            "Не забезпечено",
            formatKwh(s.unservedKwh),
            if (s.unservedKwh > 0) EnergyColors.Critical else EnergyColors.Ok
        )
    )
    AdaptiveGrid(itemCount = metrics.size, minItemWidth = 150.dp) { i, m ->
        val (title, value, color) = metrics[i]
        MetricCard(title, value, m, accent = color)
    }
}