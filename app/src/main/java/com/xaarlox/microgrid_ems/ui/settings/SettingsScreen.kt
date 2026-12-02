package com.xaarlox.microgrid_ems.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xaarlox.microgrid_ems.domain.logic.SettingsField
import com.xaarlox.microgrid_ems.domain.logic.SettingsInput
import com.xaarlox.microgrid_ems.ui.components.AppScaffold
import com.xaarlox.microgrid_ems.ui.components.CenteredContent
import com.xaarlox.microgrid_ems.ui.components.LoadingState
import com.xaarlox.microgrid_ems.ui.components.SectionCard

/** Microgrid, EMS and simulation settings */
@Composable
fun SettingsScreen(viewModel: SettingsViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    AppScaffold(
        title = "Налаштування",
        isTopLevel = false,
        onBack = onBack,
        snackbarHostState = snackbar
    ) { modifier ->
        val input = state.input
        if (input == null) {
            LoadingState("Завантаження…", modifier)
        } else CenteredContent(
            modifier
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            maxWidth = 640.dp
        ) {
            SettingsForm(
                input = input,
                errors = state.errors,
                enabled = !state.isSaving,
                onFieldChange = viewModel::onFieldChange,
                onSimulationEnabledChange = viewModel::onSimulationEnabledChange
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = viewModel::resetToDefaults,
                    enabled = !state.isSaving,
                    modifier = Modifier.weight(1f)
                ) { Text("За замовчуванням") }
                Button(
                    onClick = viewModel::save,
                    enabled = !state.isSaving,
                    modifier = Modifier.weight(1f)
                ) {
                    if (state.isSaving) CircularProgressIndicator(
                        Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                    else Text("Зберегти")
                }
            }
        }
    }
}

@Composable
private fun SettingsForm(
    input: SettingsInput,
    errors: Map<SettingsField, String>,
    enabled: Boolean,
    onFieldChange: (SettingsField, String) -> Unit,
    onSimulationEnabledChange: (Boolean) -> Unit
) {
    SectionCard("Локація (для метеопрогнозу)") {
        SettingsTextField(
            SettingsField.LOCATION_NAME,
            input.locationName,
            "Назва",
            "Відображається на екрані прогнозу",
            errors,
            enabled,
            onFieldChange,
            numeric = false
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsTextField(
                SettingsField.LATITUDE, input.latitude, "Широта, °", "−90…90",
                errors, enabled, onFieldChange, modifier = Modifier.weight(1f)
            )
            SettingsTextField(
                SettingsField.LONGITUDE, input.longitude, "Довгота, °", "−180…180",
                errors, enabled, onFieldChange, modifier = Modifier.weight(1f)
            )
        }
    }
    Spacer(Modifier.height(12.dp))
    SectionCard("Енергосистема") {
        SettingsTextField(
            SettingsField.BASE_LOAD, input.baseLoadKw, "Базове навантаження, кВт",
            "Середнє добове навантаження споживачів", errors, enabled, onFieldChange
        )
        SettingsTextField(
            SettingsField.GRID_LIMIT, input.gridLimitKw, "Ліміт обміну з мережею, кВт",
            "Дозволена потужність приєднання", errors, enabled, onFieldChange
        )
    }
    Spacer(Modifier.height(12.dp))
    SectionCard("Накопичувач (BESS)") {
        SettingsTextField(
            SettingsField.SOC_MIN, input.socMinPercent, "Мінімальний SoC, %",
            "Захист від глибокого розряду", errors, enabled, onFieldChange
        )
        SettingsTextField(
            SettingsField.SOC_MAX, input.socMaxPercent, "Максимальний SoC, %",
            "Обмеження заряду для ресурсу батареї", errors, enabled, onFieldChange
        )
        SettingsTextField(
            SettingsField.LOW_SOC_ALARM,
            input.lowSocAlarmPercent,
            "Поріг тривоги низького заряду, %",
            "Попередження оператору",
            errors,
            enabled,
            onFieldChange
        )
    }
    Spacer(Modifier.height(12.dp))
    SectionCard("Симуляція") {
        SettingsTextField(
            SettingsField.MINUTES_PER_TICK, input.minutesPerTick, "Модельних хвилин за секунду",
            "1 — реальний темп, 5 — доба за ~5 хв", errors, enabled, onFieldChange
        )
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Симуляція активна",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = input.simulationEnabled,
                onCheckedChange = onSimulationEnabledChange,
                enabled = enabled
            )
        }
    }
}

@Composable
private fun SettingsTextField(
    field: SettingsField,
    value: String,
    label: String,
    helper: String,
    errors: Map<SettingsField, String>,
    enabled: Boolean,
    onFieldChange: (SettingsField, String) -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    numeric: Boolean = true
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onFieldChange(field, it) },
        label = { Text(label) },
        isError = errors[field] != null,
        supportingText = { Text(errors[field] ?: helper) },
        singleLine = true,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (numeric) KeyboardType.Decimal else KeyboardType.Text
        ),
        modifier = modifier
    )
}