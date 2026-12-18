package id.kalupi.budgets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kalupi.data.EnvelopeRow
import id.kalupi.model.EnvelopeType
import id.kalupi.model.Money
import id.kalupi.model.MoneyFormatter
import id.kalupi.model.PaySchedule
import kotlinx.coroutines.launch

@Composable
fun PlanRoute(viewModel: PlanViewModel, schedule: PaySchedule?) {
    DisposableEffect(viewModel) { onDispose { viewModel.close() } }
    PlanScreen(viewModel, schedule)
}

@Composable
private fun PlanScreen(viewModel: PlanViewModel, schedule: PaySchedule?) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var assignTarget by remember { mutableStateOf<EnvelopeRow?>(null) }
    LaunchedEffect(schedule) { schedule?.let(viewModel::ensurePeriod) }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "To assign " + MoneyFormatter.format(state.readyToAssign),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            // shortcut: close-period action is wired in Task 12.
            TextButton(onClick = {}, enabled = false) { Text("Close period") }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            if (state.groups.isEmpty()) {
                item {
                    Text(
                        "No envelopes yet. Add a category in Settings.",
                        Modifier.padding(24.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            state.groups.forEach { group ->
                item(key = "group-${group.type}") {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(group.type.label(), style = MaterialTheme.typography.labelLarge)
                        Spacer(Modifier.weight(1f))
                        Text(
                            MoneyFormatter.format(group.total),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(group.rows, key = { it.category.id }) { row ->
                    EnvelopeRowItem(row, onClick = { assignTarget = row })
                }
            }
        }
    }

    assignTarget?.let { row ->
        AssignDialog(
            row = row,
            viewModel = viewModel,
            onDismiss = { assignTarget = null },
        )
    }
}

private fun EnvelopeType.label(): String = when (this) {
    EnvelopeType.SPENDABLE -> "Spendable"
    EnvelopeType.RESERVED -> "Reserved"
    EnvelopeType.GOAL -> "Goals"
    EnvelopeType.DEBT_SERVICE -> "Debt service"
    EnvelopeType.ADJUSTMENT -> "Adjustment"
}

@Composable
private fun EnvelopeRowItem(row: EnvelopeRow, onClick: () -> Unit) {
    Column {
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(row.category.name, Modifier.weight(1f))
                Text(
                    MoneyFormatter.format(row.available),
                    color = if (row.available.isNegative()) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                )
            }
            LinearProgressIndicator(
                progress = {
                    if (row.assigned.centavos > 0) {
                        (row.available.centavos.toFloat() / row.assigned.centavos).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

@Composable
private fun AssignDialog(row: EnvelopeRow, viewModel: PlanViewModel, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var text by remember(row.category.id) { mutableStateOf("") }
    var error by remember(row.category.id) { mutableStateOf<String?>(null) }
    val amount = runCatching { Money.parse(text) }.getOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Assign to ${row.category.name}") },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Amount") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                )
                error?.let { message ->
                    Text(
                        message,
                        Modifier.padding(top = 8.dp),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = amount != null,
                onClick = {
                    val parsed = amount ?: return@TextButton
                    scope.launch {
                        viewModel.assign(row.category.id, parsed)
                            .onFailure { error = it.message ?: "Could not assign" }
                            .onSuccess { onDismiss() }
                    }
                },
            ) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
