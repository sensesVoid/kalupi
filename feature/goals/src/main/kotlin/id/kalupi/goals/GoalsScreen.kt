package id.kalupi.goals

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kalupi.model.Money
import id.kalupi.model.MoneyFormatter
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun GoalsRoute(viewModel: GoalsViewModel, onOpenPlan: () -> Unit) {
    DisposableEffect(viewModel) { onDispose { viewModel.close() } }
    GoalsScreen(viewModel, onOpenPlan)
}

@Composable
private fun GoalsScreen(viewModel: GoalsViewModel, onOpenPlan: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var editTarget by remember { mutableStateOf<GoalRow?>(null) }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onOpenPlan) { Text("Back to Plan") }
            Text(
                "Goals",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 8.dp).semantics { heading() },
            )
        }
        if (state.rows.isEmpty()) {
            Text(
                "Wala pang goals. Add a target to a category in Settings and it will show up here.",
                Modifier.padding(24.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(state.rows, key = { it.category.id }) { row ->
                GoalRowItem(row, onClick = { editTarget = row })
            }
        }
    }

    editTarget?.let { row ->
        GoalEditDialog(
            row = row,
            viewModel = viewModel,
            onDismiss = { editTarget = null },
        )
    }
}

@Composable
private fun GoalRowItem(row: GoalRow, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .clickable(onClickLabel = "Edit goal ${row.name}", onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(row.name, Modifier.weight(1f))
            Text(
                MoneyFormatter.format(row.available),
                color = if (row.available.isNegative()) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.semantics {
                    contentDescription =
                        "Available ${MoneyFormatter.format(row.available)} of ${MoneyFormatter.format(row.target)} for ${row.name}"
                },
            )
        }
        Text(
            "of ${MoneyFormatter.format(row.target)} by ${row.targetDate}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "${MoneyFormatter.format(row.paceRequiredPerPeriod)} per period · ${row.paceText}",
            style = MaterialTheme.typography.bodySmall,
            color = if (!row.paceOnTrack) {
                MaterialTheme.colorScheme.error
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
        )
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
private fun GoalEditDialog(row: GoalRow, viewModel: GoalsViewModel, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var targetText by remember(row.category.id) { mutableStateOf(MoneyFormatter.format(row.target)) }
    var dateText by remember(row.category.id) { mutableStateOf(row.targetDate.toString()) }
    var error by remember(row.category.id) { mutableStateOf<String?>(null) }
    var busy by remember(row.category.id) { mutableStateOf(false) }

    val target = runCatching { Money.parse(targetText) }.getOrNull()
    val targetDate = runCatching { LocalDate.parse(dateText.trim()) }.getOrNull()
    val isValid = target != null && targetDate != null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Goal ${row.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = targetText,
                    onValueChange = { targetText = it },
                    label = { Text("Target") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = dateText,
                    onValueChange = { dateText = it },
                    label = { Text("Target date (YYYY-MM-DD)") },
                    singleLine = true,
                    isError = dateText.isNotBlank() && targetDate == null,
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let { message ->
                    Text(
                        message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = isValid && !busy,
                onClick = {
                    val targetValue = target ?: return@TextButton
                    val dateValue = targetDate ?: return@TextButton
                    busy = true
                    scope.launch {
                        try {
                            viewModel.updateGoal(row.category, targetValue, dateValue)
                                .onFailure {
                                    error = it.message ?: "Could not save the goal. Check the target and date, then try again."
                                }
                                .onSuccess { onDismiss() }
                        } catch (e: CancellationException) {
                            throw e
                        } finally {
                            busy = false
                        }
                    }
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
