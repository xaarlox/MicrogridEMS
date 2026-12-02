package com.xaarlox.microgrid_ems.ui.sources

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.xaarlox.microgrid_ems.domain.logic.SourceField
import com.xaarlox.microgrid_ems.domain.model.SourceType
import com.xaarlox.microgrid_ems.ui.components.AppScaffold
import com.xaarlox.microgrid_ems.ui.components.CenteredContent
import com.xaarlox.microgrid_ems.ui.components.LoadingState

/** Create / edit form for an energy asset */
@Composable
fun SourceEditScreen(
    viewModel: SourceEditViewModel,
    onClose: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.isFinished) {
        if (state.isFinished) onClose()
    }
    LaunchedEffect(state.errorMessage) {
        state.errorMessage?.let {
            snackbar.showSnackbar(it)
            viewModel.dismissError()
        }
    }

    AppScaffold(
        title = if (state.isNew) "Новий енергооб'єкт" else "Редагування об'єкта",
        isTopLevel = false,
        onBack = onClose,
        snackbarHostState = snackbar,
        actions = {
            if (!state.isNew && !state.isLoading) {
                IconButton(onClick = { confirmDelete = true }) {
                    Icon(Icons.Filled.Delete, contentDescription = "Видалити об'єкт")
                }
            }
        }
    ) { modifier ->
        if (state.isLoading) {
            LoadingState("Завантаження…", modifier)
        } else {
            SourceForm(
                state = state,
                modifier = modifier,
                onNameChange = viewModel::onNameChange,
                onTypeChange = viewModel::onTypeChange,
                onRatedPowerChange = viewModel::onRatedPowerChange,
                onCapacityChange = viewModel::onCapacityChange,
                onActiveChange = viewModel::onActiveChange,
                onSave = viewModel::save
            )
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Видалити об'єкт?") },
            text = { Text("«${state.name}» буде видалено з реєстру.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.delete()
                }) { Text("Видалити") }
            },
            dismissButton = {
                TextButton(onClick = {
                    confirmDelete = false
                }) { Text("Скасувати") }
            }
        )
    }
}

@Composable
fun SourceForm(
    state: SourceFormState,
    modifier: Modifier = Modifier,
    onNameChange: (String) -> Unit = {},
    onTypeChange: (SourceType) -> Unit = {},
    onRatedPowerChange: (String) -> Unit = {},
    onCapacityChange: (String) -> Unit = {},
    onActiveChange: (Boolean) -> Unit = {},
    onSave: () -> Unit = {}
) {
    CenteredContent(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        maxWidth = 600.dp
    ) {
        Text("Тип об'єкта", style = MaterialTheme.typography.titleMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SourceType.entries.forEach { type ->
                FilterChip(
                    selected = state.type == type,
                    onClick = { onTypeChange(type) },
                    enabled = !state.isSaving,
                    label = { Text(type.title) }
                )
            }
        }
        Spacer(Modifier.height(8.dp))

        FormField(
            value = state.name,
            onValueChange = onNameChange,
            label = "Назва",
            error = state.errors[SourceField.NAME],
            helper = "Напр.: «СЕС на даху корпусу №2»",
            enabled = !state.isSaving,
            tag = "field_name"
        )
        FormField(
            value = state.ratedPower,
            onValueChange = onRatedPowerChange,
            label = if (state.type == SourceType.BATTERY) "Потужність інвертора, кВт" else "Номінальна потужність, кВт",
            error = state.errors[SourceField.RATED_POWER],
            helper = when (state.type) {
                SourceType.SOLAR -> "Пікова потужність масиву модулів (кВт пік)"
                SourceType.WIND -> "Потужність при номінальній швидкості вітру 12 м/с"
                SourceType.BATTERY -> "Максимальна потужність заряду / розряду"
            },
            keyboardType = KeyboardType.Decimal,
            enabled = !state.isSaving,
            tag = "field_power"
        )
        if (state.showCapacity) {
            FormField(
                value = state.capacity,
                onValueChange = onCapacityChange,
                label = "Ємність, кВт·год",
                error = state.errors[SourceField.CAPACITY],
                helper = "Корисна ємність накопичувача",
                keyboardType = KeyboardType.Decimal,
                enabled = !state.isSaving,
                tag = "field_capacity"
            )
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "Об'єкт у роботі",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.weight(1f)
            )
            Switch(
                checked = state.isActive,
                onCheckedChange = onActiveChange,
                enabled = !state.isSaving
            )
        }

        Button(
            onClick = onSave,
            enabled = !state.isSaving,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .testTag("save_button")
        ) {
            if (state.isSaving) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Text(if (state.isNew) "Додати до реєстру" else "Зберегти зміни")
            }
        }
    }
}

@Composable
private fun FormField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    error: String?,
    helper: String,
    tag: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    enabled: Boolean = true
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        isError = error != null,
        supportingText = { Text(error ?: helper) },
        singleLine = true,
        enabled = enabled,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Next),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
    )
}