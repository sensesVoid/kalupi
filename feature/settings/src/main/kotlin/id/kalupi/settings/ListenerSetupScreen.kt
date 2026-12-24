package id.kalupi.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun ListenerSetupScreen(
    viewModel: ListenerSetupViewModel,
    onBack: () -> Unit,
    openSettings: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Coming back from system settings is when the permission may have changed.
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose { }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) { Text("Back") }
            Text(
                "Notification access",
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
            Text(
                if (state.enabled) "Status: notification access is on." else "Status: notification access is off.",
                style = MaterialTheme.typography.titleMedium,
            )
            if (state.inactive) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Listener appears inactive",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(
                        "Kalupi is allowed to read notifications, but nothing has arrived " +
                            "recently (last seen ${state.lastSeenText ?: "unknown"}). " +
                            "Your phone maker may be stopping Kalupi in the background — " +
                            "see the steps below.",
                    )
                }
            } else if (state.lastSeenText != null) {
                Text(
                    "Last seen: ${state.lastSeenText}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Text(
                "What Kalupi reads: the title and text of notifications from your supported " +
                    "bank and wallet apps (GCash, Maya, and major banks). It looks only for a " +
                    "payment amount and who was paid, then puts it in a review queue for you " +
                    "to confirm — it never adds a transaction by itself.",
            )
            Text(
                "Everything stays on this device. Notification text is never sent anywhere " +
                    "and nothing leaves the device.",
            )
            Text(
                "The permission is granted in Android system settings — Kalupi cannot turn " +
                    "it on by itself.",
            )

            Button(onClick = openSettings) { Text("Open notification access settings") }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                "If notifications stop arriving",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                "Xiaomi, OPPO, vivo and realme phones often stop apps running in the " +
                    "background. If Kalupi stops capturing, do this once:",
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("• Xiaomi: Security → Autostart → turn on Kalupi.")
                Text("• OPPO / realme: Phone Manager → Autostart → turn on Kalupi.")
                Text("• vivo: i Manager → Autostart → turn on Kalupi.")
                Text(
                    "• On all of them: set Kalupi's battery usage to Unrestricted, " +
                        "exempting it from battery optimisation.",
                )
            }
        }
    }
}
