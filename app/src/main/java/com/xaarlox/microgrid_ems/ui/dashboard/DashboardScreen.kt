package com.xaarlox.microgrid_ems.ui.dashboard

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xaarlox.microgrid_ems.domain.model.FaultState
import com.xaarlox.microgrid_ems.domain.model.MicrogridSnapshot
import com.xaarlox.microgrid_ems.domain.model.OperatingMode
import com.xaarlox.microgrid_ems.ui.components.AdaptiveGrid
import com.xaarlox.microgrid_ems.ui.components.AppScaffold
import com.xaarlox.microgrid_ems.ui.components.CenteredContent
import com.xaarlox.microgrid_ems.ui.components.ChartSeries
import com.xaarlox.microgrid_ems.ui.components.LineChart
import com.xaarlox.microgrid_ems.ui.components.LoadingState
import com.xaarlox.microgrid_ems.ui.components.MessageBanner
import com.xaarlox.microgrid_ems.ui.components.MetricCard
import com.xaarlox.microgrid_ems.ui.components.SectionCard
import com.xaarlox.microgrid_ems.ui.components.StatusBadge
import com.xaarlox.microgrid_ems.ui.theme.EnergyColors
import com.xaarlox.microgrid_ems.ui.util.formatDayTime
import com.xaarlox.microgrid_ems.ui.util.formatKw
import com.xaarlox.microgrid_ems.ui.util.formatNumber
import com.xaarlox.microgrid_ems.ui.util.formatPercent
import com.xaarlox.microgrid_ems.ui.util.formatTime
import kotlin.math.abs

/** Real-time microgrid energy balance monitoring screen */
@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    onOpenSettings: () -> Unit
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    AppScaffold(
        title = "Моніторинг мікрогріду",
        actions = {
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Filled.Settings, contentDescription = "Налаштування")
            }
        }
    ) { modifier ->
        DashboardContent(
            state = state,
            modifier = modifier,
            onGridOutage = viewModel::setGridOutage,
            onPeakLoad = viewModel::setPeakLoad,
            onHeavyClouds = viewModel::setHeavyClouds,
            onWindCalm = viewModel::setWindCalm,
            onResetFaults = viewModel::resetFaults
        )
    }
}

/** Stateless screen content (used in UI tests) */
@Composable
fun DashboardContent(
    state: DashboardUiState,
    modifier: Modifier = Modifier,
    onGridOutage: (Boolean) -> Unit = {},
    onPeakLoad: (Boolean) -> Unit = {},
    onHeavyClouds: (Boolean) -> Unit = {},
    onWindCalm: (Boolean) -> Unit = {},
    onResetFaults: () -> Unit = {}
) {
    val snapshot = state.snapshot
    if (snapshot == null) {
        if (state.errorMessage != null) {
            MessageBanner(state.errorMessage, modifier.padding(16.dp))
        } else {
            LoadingState("Запуск моніторингу…", modifier)
        }
        return
    }

    CenteredContent(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        StatusHeader(snapshot, state.unacknowledgedAlarms)
        state.errorMessage?.let {
            Spacer(Modifier.height(8.dp))
            MessageBanner(it)
        }
        Spacer(Modifier.height(12.dp))
        PowerCards(snapshot, state)
        Spacer(Modifier.height(12.dp))
        PowerChartSection(state.history)
        Spacer(Modifier.height(12.dp))
        SocChartSection(state.history)
        Spacer(Modifier.height(12.dp))
        PowerQualitySection(snapshot)
        Spacer(Modifier.height(12.dp))
        FaultSimulationSection(
            faults = state.faults,
            onGridOutage = onGridOutage,
            onPeakLoad = onPeakLoad,
            onHeavyClouds = onHeavyClouds,
            onWindCalm = onWindCalm,
            onReset = onResetFaults
        )
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun StatusHeader(snapshot: MicrogridSnapshot, alarms: Int) {
    val modeColor = when (snapshot.mode) {
        OperatingMode.ISLANDED -> EnergyColors.Warning
        OperatingMode.EXPORTING -> EnergyColors.Ok
        OperatingMode.IMPORTING -> EnergyColors.Grid
        OperatingMode.BALANCED -> EnergyColors.Info
    }
    Text(
        "Модельний час: ${formatDayTime(snapshot.timestamp)}",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    Spacer(Modifier.height(6.dp))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        StatusBadge(snapshot.mode.title, modeColor, Modifier.testTag("mode_badge"))
        StatusBadge(
            "Покриття ВДЕ+BESS: ${formatPercent(snapshot.localCoveragePercent)}",
            EnergyColors.Ok
        )
        if (alarms > 0) StatusBadge("Непідтверджених тривог: $alarms", EnergyColors.Critical)
    }
}

@Composable
private fun PowerCards(snapshot: MicrogridSnapshot, state: DashboardUiState) {
    val socProgress by animateFloatAsState(
        targetValue = (snapshot.socPercent / 100.0).toFloat().coerceIn(0f, 1f),
        label = "soc"
    )
    AdaptiveGrid(itemCount = 6) { index, m ->
        when (index) {
            0 -> {
                MetricCard(
                    "Сонячна генерація", formatKw(snapshot.pvKw), m,
                    subtitle = "G = ${
                        formatNumber(
                            snapshot.irradianceWm2,
                            0
                        )
                    } Вт/м², ${formatNumber(snapshot.ambientTempC)} °C",
                    accent = EnergyColors.Solar
                )
            }

            1 -> {
                MetricCard(
                    "Вітрова генерація", formatKw(snapshot.windKw), m,
                    subtitle = "v = ${formatNumber(snapshot.windSpeedMs)} м/с",
                    accent = EnergyColors.Wind
                )
            }

            2 -> {
                MetricCard(
                    "Навантаження", formatKw(snapshot.loadKw), m,
                    subtitle = if (snapshot.unservedKw > 0.01) "Не забезпечено ${formatKw(snapshot.unservedKw)}"
                    else "Повністю забезпечено",
                    accent = EnergyColors.Load
                )
            }

            3 -> {
                MetricCard(
                    "Накопичувач BESS", formatPercent(snapshot.socPercent), m,
                    subtitle = when {
                        !state.capacity.hasBattery -> "Не встановлено"
                        snapshot.batteryKw > 0.05 -> "Заряд ${formatKw(snapshot.batteryKw)}"
                        snapshot.batteryKw < -0.05 -> "Розряд ${formatKw(-snapshot.batteryKw)}"
                        else -> "Очікування"
                    },
                    accent = EnergyColors.Battery,
                    footer = {
                        Spacer(Modifier.height(6.dp))
                        LinearProgressIndicator(
                            progress = { socProgress },
                            modifier = Modifier.fillMaxWidth(),
                            color = if (snapshot.socPercent < 20) EnergyColors.Critical else EnergyColors.Battery
                        )
                    }
                )
            }

            4 -> {
                MetricCard(
                    "Зовнішня мережа",
                    when {
                        !snapshot.gridAvailable -> "Відключена"
                        snapshot.gridKw > 0.05 -> "↓ ${formatKw(snapshot.gridKw)}"
                        snapshot.gridKw < -0.05 -> "↑ ${formatKw(-snapshot.gridKw)}"
                        else -> formatKw(0.0)
                    },
                    m,
                    subtitle = when {
                        !snapshot.gridAvailable -> "Острівний режим"
                        snapshot.gridKw > 0.05 -> "Імпорт"
                        snapshot.gridKw < -0.05 -> "Експорт"
                        else -> "Без обміну"
                    },
                    accent = EnergyColors.Grid
                )
            }

            5 -> {
                MetricCard(
                    "Генерація ВДЕ", formatKw(snapshot.generationKw), m,
                    subtitle = if (snapshot.curtailedKw > 0.05) "Обмежено ${formatKw(snapshot.curtailedKw)}"
                    else "Встановлено ${formatKw(state.capacity.renewableKw)}",
                    accent = EnergyColors.Ok
                )
            }
        }
    }
}

@Composable
private fun PowerChartSection(history: List<MicrogridSnapshot>) {
    SectionCard("Баланс потужностей") {
        LineChart(
            series = listOf(
                ChartSeries("Генерація ВДЕ", EnergyColors.Ok, history.map { it.generationKw }),
                ChartSeries("Навантаження", EnergyColors.Load, history.map { it.loadKw }),
                ChartSeries("Мережа (+імпорт)", EnergyColors.Grid, history.map { it.gridKw }),
                ChartSeries("BESS (+заряд)", EnergyColors.Battery, history.map { it.batteryKw })
            ),
            startLabel = history.firstOrNull()?.let { formatTime(it.timestamp) },
            endLabel = history.lastOrNull()?.let { formatTime(it.timestamp) }
        )
    }
}

@Composable
private fun SocChartSection(history: List<MicrogridSnapshot>) {
    SectionCard("Рівень заряду BESS") {
        LineChart(
            series = listOf(
                ChartSeries(
                    "SoC",
                    EnergyColors.Battery,
                    history.map { it.socPercent })
            ),
            chartHeight = 110.dp,
            unit = "%",
            fixedMin = 0.0,
            fixedMax = 100.0,
            startLabel = history.firstOrNull()?.let { formatTime(it.timestamp) },
            endLabel = history.lastOrNull()?.let { formatTime(it.timestamp) }
        )
    }
}

@Composable
private fun PowerQualitySection(snapshot: MicrogridSnapshot) {
    fun deviationColor(deviation: Double, warn: Double, crit: Double): Color = when {
        deviation > crit -> EnergyColors.Critical
        deviation > warn -> EnergyColors.Warning
        else -> EnergyColors.Ok
    }

    val voltageDeviation = abs(snapshot.voltageV - 230.0) / 230.0
    val frequencyDeviation = abs(snapshot.frequencyHz - 50.0)

    SectionCard("Якість електроенергії (ДСТУ EN 50160)") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricCard(
                "Напруга", "${formatNumber(snapshot.voltageV)} В", Modifier.weight(1f),
                subtitle = "Норма 207–253 В",
                accent = deviationColor(voltageDeviation, 0.05, 0.10)
            )
            MetricCard(
                "Частота", "${formatNumber(snapshot.frequencyHz, 2)} Гц", Modifier.weight(1f),
                subtitle = "Норма 49,5–50,5 Гц",
                accent = deviationColor(frequencyDeviation, 0.5, 2.0)
            )
        }
    }
}

@Composable
private fun FaultSimulationSection(
    faults: FaultState,
    onGridOutage: (Boolean) -> Unit,
    onPeakLoad: (Boolean) -> Unit,
    onHeavyClouds: (Boolean) -> Unit,
    onWindCalm: (Boolean) -> Unit,
    onReset: () -> Unit
) {
    SectionCard(
        "Моделювання нештатних ситуацій",
        trailing = {
            if (faults.anyActive) TextButton(onClick = onReset) { Text("Скинути") }
        }
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = faults.gridOutage,
                onClick = { onGridOutage(!faults.gridOutage) },
                label = { Text("Аварія мережі") })
            FilterChip(
                selected = faults.peakLoad,
                onClick = { onPeakLoad(!faults.peakLoad) },
                label = { Text("Пікове навантаження") })
            FilterChip(
                selected = faults.heavyClouds,
                onClick = { onHeavyClouds(!faults.heavyClouds) },
                label = { Text("Щільна хмарність") })
            FilterChip(
                selected = faults.windCalm,
                onClick = { onWindCalm(!faults.windCalm) },
                label = { Text("Штиль") })
        }
        Text(
            "Сценарії впливають на симуляцію одразу; реакцію EMS видно на графіках і в журналі тривог.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp)
        )
    }
}