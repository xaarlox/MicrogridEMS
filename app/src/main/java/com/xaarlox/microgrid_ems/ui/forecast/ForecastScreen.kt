package com.xaarlox.microgrid_ems.ui.forecast

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xaarlox.microgrid_ems.domain.model.DailyForecast
import com.xaarlox.microgrid_ems.domain.model.DataOrigin
import com.xaarlox.microgrid_ems.ui.components.AdaptiveGrid
import com.xaarlox.microgrid_ems.ui.components.AppScaffold
import com.xaarlox.microgrid_ems.ui.components.CenteredContent
import com.xaarlox.microgrid_ems.ui.components.ChartSeries
import com.xaarlox.microgrid_ems.ui.components.EmptyState
import com.xaarlox.microgrid_ems.ui.components.LineChart
import com.xaarlox.microgrid_ems.ui.components.LoadingState
import com.xaarlox.microgrid_ems.ui.components.MessageBanner
import com.xaarlox.microgrid_ems.ui.components.MetricCard
import com.xaarlox.microgrid_ems.ui.components.SectionCard
import com.xaarlox.microgrid_ems.ui.theme.EnergyColors
import com.xaarlox.microgrid_ems.ui.util.formatDateTime
import com.xaarlox.microgrid_ems.ui.util.formatIsoDate
import com.xaarlox.microgrid_ems.ui.util.formatKw
import com.xaarlox.microgrid_ems.ui.util.formatKwh
import com.xaarlox.microgrid_ems.ui.util.formatNumber
import com.xaarlox.microgrid_ems.ui.util.formatPercent

/** 3-day PV/wind generation forecast based on Open-Meteo data */
@Composable
fun ForecastScreen(viewModel: ForecastViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    AppScaffold(
        title = "Прогноз генерації", actions = {
            IconButton(onClick = viewModel::refresh, enabled = !state.isLoading) {
                Icon(Icons.Filled.Refresh, contentDescription = "Оновити прогноз")
            }
        }) { modifier ->
        ForecastContent(
            state = state,
            modifier = modifier,
            onSelectDay = viewModel::selectDay,
            onRetry = viewModel::refresh
        )
    }
}

@Composable
fun ForecastContent(
    state: ForecastUiState,
    modifier: Modifier = Modifier,
    onSelectDay: (Int) -> Unit = {},
    onRetry: () -> Unit = {}
) {
    if (state.isLoading && state.days.isEmpty()) {
        LoadingState("Завантаження метеопрогнозу…", modifier)
        return
    }
    CenteredContent(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        if (state.isLoading) LinearProgressIndicator(Modifier.fillMaxWidth())
        LocationHeader(state)

        state.errorMessage?.let { error ->
            Spacer(Modifier.height(8.dp))
            MessageBanner(
                if (state.isStale) "$error. Показано збережений прогноз від ${
                    state.fetchedAt?.let(
                        ::formatDateTime
                    ) ?: "—"
                }"
                else error,
                color = if (state.isStale) EnergyColors.Warning else MaterialTheme.colorScheme.error
            )
        }

        if (state.days.isEmpty()) {
            EmptyState(
                title = "Прогноз недоступний",
                text = "Перевірте підключення до Інтернету та координати в налаштуваннях.",
                actionLabel = "Спробувати ще раз",
                onAction = onRetry
            )
        } else {
            Spacer(Modifier.height(12.dp))
            Text(
                "Очікувана генерація за ${state.days.size} доби: ${formatKwh(state.totalKwh)}",
                style = MaterialTheme.typography.titleMedium
            )
            Spacer(Modifier.height(8.dp))
            DaySelector(state.days, state.selectedDayIndex, onSelectDay)

            state.selectedDay?.let { day ->
                Spacer(Modifier.height(12.dp))
                DayDetails(day)
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun LocationHeader(state: ForecastUiState) {
    Column(Modifier.padding(top = 4.dp)) {
        Text(
            "${state.locationName} (${
                formatNumber(
                    state.latitude, 2
                )
            }°, ${formatNumber(state.longitude, 2)}°)", style = MaterialTheme.typography.titleMedium
        )
        val origin = when (state.origin) {
            DataOrigin.NETWORK -> "оновлено з мережі"
            DataOrigin.CACHE -> "з локального кешу"
            null -> ""
        }
        state.fetchedAt?.let {
            Text(
                "Дані: ${formatDateTime(it)}, $origin",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            "Розрахунок для СЕС ${formatKw(state.capacity.solarKw)} та ВЕУ ${formatKw(state.capacity.windKw)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun DaySelector(days: List<DailyForecast>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        days.forEachIndexed { index, day ->
            val isSelected = index == selected
            Card(
                onClick = { onSelect(index) }, colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Column(
                    Modifier
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .width(110.dp)
                ) {
                    Text(formatIsoDate(day.date), style = MaterialTheme.typography.labelMedium)
                    Text(
                        formatKwh(day.totalKwh),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Хмарність ${formatPercent(day.avgCloudCover)}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@Composable
private fun DayDetails(day: DailyForecast) {
    val metrics = listOf(
        Triple("Сонячна генерація", formatKwh(day.pvKwh), EnergyColors.Solar),
        Triple("Вітрова генерація", formatKwh(day.windKwh), EnergyColors.Wind),
        Triple(
            "Пікова потужність", "${formatKw(day.peakKw)} о ${day.peakHour}:00", EnergyColors.Ok
        ),
        Triple("Середня температура", "${formatNumber(day.avgTemperatureC)} °C", EnergyColors.Load)
    )
    AdaptiveGrid(itemCount = metrics.size) { i, m ->
        val (title, value, color) = metrics[i]
        MetricCard(title, value, m, accent = color)
    }
    Spacer(Modifier.height(12.dp))
    SectionCard("Погодинний прогноз потужності") {
        LineChart(
            series = listOf(
                ChartSeries("СЕС", EnergyColors.Solar, day.hours.map { it.pvKw }),
                ChartSeries("ВЕУ", EnergyColors.Wind, day.hours.map { it.windKw })
            ), startLabel = "00:00", endLabel = "23:00"
        )
    }
    Spacer(Modifier.height(12.dp))
    SectionCard("Метеоумови (кожні 3 год)") {
        HourRow("Час", "Опром., Вт/м²", "Вітер, м/с", "Генерація", header = true)
        day.hours.filter { it.weather.hour % 3 == 0 }.forEach { h ->
            HorizontalDivider()
            HourRow(
                "${h.weather.hour.toString().padStart(2, '0')}:00",
                formatNumber(h.weather.irradianceWm2, 0),
                formatNumber(h.weather.windSpeed10mMs),
                formatKw(h.totalKw)
            )
        }
    }
}

@Composable
private fun HourRow(a: String, b: String, c: String, d: String, header: Boolean = false) {
    val style =
        if (header) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodyMedium
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
    ) {
        Text(a, style = style, modifier = Modifier.weight(0.8f))
        Text(b, style = style, modifier = Modifier.weight(1.2f))
        Text(c, style = style, modifier = Modifier.weight(1f))
        Text(d, style = style, modifier = Modifier.weight(1.2f))
    }
}