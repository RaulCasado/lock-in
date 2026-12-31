package com.raul.lockin.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.raul.lockin.R
import com.raul.lockin.core.designsystem.components.LockInTextButton

@Composable
internal fun DataSettingsScreen(onBack: () -> Unit, viewModel: SettingsViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val csvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let { viewModel.exportCsv(it.toString()) }
    }
    val jsonLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { viewModel.exportJson(it.toString()) }
    }
    DataSettingsContent(
        state,
        onBack,
        { csvLauncher.launch("${state.exportFileName}.csv") },
        { jsonLauncher.launch("${state.exportFileName}.json") },
        viewModel::deleteMeasurements,
    )
}

@Composable
internal fun DataSettingsContent(
    state: SettingsUiState,
    onBack: () -> Unit,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    onDelete: () -> Unit,
) {
    var showDeleteDialog by rememberSaveable { mutableStateOf(false) }
    SettingsDetailScreen(stringResource(R.string.settings_data_title), onBack, spacing = 12.dp) {
        state.lastImportLabel?.let { SettingsNoteText(stringResource(R.string.settings_last_sync, it)) }
        LockInTextButton(stringResource(R.string.settings_export_csv), onExportCsv, Modifier.padding(top = 8.dp))
        LockInTextButton(stringResource(R.string.settings_export_json), onExportJson)
        Spacer(Modifier.height(28.dp))
        LockInTextButton(
            text = stringResource(R.string.settings_delete_action),
            onClick = { showDeleteDialog = true },
            enabled = !state.deleting,
            contentColor = MaterialTheme.colorScheme.error,
        )
    }
    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = {
                Text(
                    stringResource(R.string.settings_delete_title),
                    Modifier.semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall,
                )
            },
            text = { Text(stringResource(R.string.settings_delete_body)) },
            confirmButton = {
                TextButton({
                    showDeleteDialog = false
                    onDelete()
                }) {
                    Text(stringResource(R.string.settings_delete_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton({ showDeleteDialog = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
