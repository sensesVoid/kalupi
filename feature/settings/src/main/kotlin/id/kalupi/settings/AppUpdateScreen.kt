package id.kalupi.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kalupi.data.update.UpdateMode

@Composable
fun AppUpdateScreen(viewModel: AppUpdateViewModel, onBack: () -> Unit) {
    DisposableEffect(viewModel) { onDispose { viewModel.close() } }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    LaunchedEffect(viewModel) {
        viewModel.events.collect { intent ->
            runCatching { context.startActivity(intent) }
        }
    }
    LifecycleResumeEffect(viewModel) {
        viewModel.refreshPermission()
        onPauseOrDispose { }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("Back") }
            Text(
                "App updates",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 8.dp).semantics { heading() },
            )
        }
        Text(
            "Current version: ${state.currentVersion}",
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            "Update mode",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = state.mode == UpdateMode.MANUAL,
                onClick = { viewModel.setMode(UpdateMode.MANUAL) },
                label = { Text("Manual") },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            )
            FilterChip(
                selected = state.mode == UpdateMode.AUTO,
                onClick = { viewModel.setMode(UpdateMode.AUTO) },
                label = { Text("Automatic") },
                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
            )
        }
        Text(
            if (state.mode == UpdateMode.MANUAL) {
                "Manual: you check for updates with the button below."
            } else {
                "Automatic: when Kalupi starts, it checks for updates (at most once a day), " +
                    "downloads a new version, and opens the install screen. Android asks you " +
                    "to confirm the install; Kalupi cannot install it without your tap."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        state.message?.let { message ->
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = if (state.stage == AppUpdateStage.ERROR) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
            )
        }

        when (state.stage) {
            AppUpdateStage.AVAILABLE -> {
                Button(onClick = viewModel::downloadAndInstall, modifier = Modifier.fillMaxWidth()) {
                    Text("Update to ${state.availableVersion}")
                }
            }
            AppUpdateStage.READY_TO_INSTALL -> {
                Button(onClick = viewModel::install, modifier = Modifier.fillMaxWidth()) {
                    Text("Install update")
                }
            }
            AppUpdateStage.NEEDS_PERMISSION -> {
                Button(onClick = viewModel::openInstallPermissionSettings, modifier = Modifier.fillMaxWidth()) {
                    Text("Allow app installs")
                }
            }
            AppUpdateStage.CHECKING, AppUpdateStage.DOWNLOADING -> {
                Button(onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth()) {
                    Text(if (state.stage == AppUpdateStage.CHECKING) "Checking…" else "Downloading…")
                }
            }
            AppUpdateStage.IDLE, AppUpdateStage.UP_TO_DATE, AppUpdateStage.ERROR -> {
                Button(onClick = viewModel::check, modifier = Modifier.fillMaxWidth()) {
                    Text("Check for updates")
                }
            }
        }

        Text(
            "Kalupi checks its releases on GitHub for a newer version. The update check uses " +
                "the internet; no financial data is sent.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
