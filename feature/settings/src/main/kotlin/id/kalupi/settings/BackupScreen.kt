package id.kalupi.settings

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun BackupScreen(viewModel: BackupViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val prefs = remember(context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
    var warningAcknowledged by remember {
        mutableStateOf(prefs.getBoolean(KEY_WARNING_ACKNOWLEDGED, false))
    }

    var exportPassphrase by remember { mutableStateOf("") }
    var exportConfirm by remember { mutableStateOf("") }
    var restorePassphrase by remember { mutableStateOf("") }
    var pendingRestoreUri by remember { mutableStateOf<Uri?>(null) }
    var showRestoreConfirm by remember { mutableStateOf(false) }

    val working = state is BackupState.Working
    val exportReady = warningAcknowledged && exportPassphrase.isNotEmpty() &&
        exportPassphrase == exportConfirm && !working

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri != null) {
            viewModel.export(exportPassphrase.toCharArray(), exportConfirm.toCharArray(), uri)
            exportPassphrase = ""
            exportConfirm = ""
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pendingRestoreUri = uri
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) { Text("Back") }
            Text(
                "Backup & restore",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 8.dp).semantics { heading() },
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!warningAcknowledged) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Keep your passphrase safe",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        "If you lose this passphrase, nobody can recover your backup — " +
                            "not even Kalupi. There is no reset and no recovery. " +
                            "Ingatan ito; mawala ang passphrase, mawawala rin ang backup.",
                    )
                    Button(
                        onClick = {
                            prefs.edit().putBoolean(KEY_WARNING_ACKNOWLEDGED, true).apply()
                            warningAcknowledged = true
                        },
                    ) { Text("I understand") }
                }
            }

            Text(
                "Create a backup",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                "An encrypted file that you keep yourself — nothing is uploaded. " +
                    "I-save ito sa lugar na mapagkakatiwalaan mo.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = exportPassphrase,
                onValueChange = { exportPassphrase = it },
                label = { Text("Passphrase") },
                supportingText = { Text("You'll need this exact passphrase to restore.") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                singleLine = true,
                enabled = !working,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = exportConfirm,
                onValueChange = { exportConfirm = it },
                label = { Text("Confirm passphrase") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                singleLine = true,
                enabled = !working,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { if (exportReady) exportLauncher.launch("kalupi-backup.kalupi") },
                enabled = exportReady,
            ) { Text("Create backup") }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                "Restore a backup",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                "Restoring replaces what is on this device with the backup's contents. " +
                    "Restorse lang kapag sigurado ka na.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Button(
                onClick = { restoreLauncher.launch(arrayOf("*/*")) },
                enabled = !working,
            ) { Text("Choose backup file") }

            if (pendingRestoreUri != null) {
                Text(
                    "A backup file is selected.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = restorePassphrase,
                    onValueChange = { restorePassphrase = it },
                    label = { Text("Backup passphrase") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    enabled = !working,
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = { showRestoreConfirm = true },
                    enabled = restorePassphrase.isNotEmpty() && !working,
                ) { Text("Restore backup") }
            }

            if (working) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CircularProgressIndicator(Modifier.size(20.dp))
                    Text("Working… sandali lang.")
                }
            }
            when (val current = state) {
                is BackupState.Exported -> Text(
                    "Backup saved. Keep the file and your passphrase safe.",
                )
                BackupState.Restored -> Text("Backup restored.")
                is BackupState.Error -> Text(
                    current.message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
                else -> Unit
            }
        }
    }

    if (showRestoreConfirm && pendingRestoreUri != null) {
        AlertDialog(
            onDismissRequest = { showRestoreConfirm = false },
            title = { Text("Restore this backup?") },
            text = {
                Text(
                    "This replaces everything on this device. Accounts, transactions and " +
                        "envelopes here will be replaced by the backup's contents.",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.restore(restorePassphrase.toCharArray(), pendingRestoreUri!!)
                        restorePassphrase = ""
                        pendingRestoreUri = null
                        showRestoreConfirm = false
                    },
                ) { Text("Restore") }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreConfirm = false }) { Text("Cancel") }
            },
        )
    }
}

private const val PREFS_NAME = "kalupi_backup"
private const val KEY_WARNING_ACKNOWLEDGED = "warning_acknowledged"
