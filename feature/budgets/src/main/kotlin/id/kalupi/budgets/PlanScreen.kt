package id.kalupi.budgets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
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
fun PlanRoute(viewModel: PlanViewModel, schedule: PaySchedule?, onOpenDebts: () -> Unit = {}, onOpenGoals: () -> Unit = {}) {
    DisposableEffect(viewModel) { onDispose { viewModel.close() } }
    PlanScreen(viewModel, schedule, onOpenDebts, onOpenGoals)
}

@Composable
private fun PlanScreen(viewModel: PlanViewModel, schedule: PaySchedule?, onOpenDebts: () -> Unit, onOpenGoals: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var assignTarget by remember { mutableStateOf<EnvelopeRow?>(null) }
    var moveTarget by remember { mutableStateOf<EnvelopeRow?>(null) }
    var coverTarget by remember { mutableStateOf<EnvelopeRow?>(null) }
    var showCloseConfirm by remember { mutableStateOf(false) }
    var closeError by remember { mutableStateOf<String?>(null) }
    var closeBusy by remember { mutableStateOf(false) }
    val allRows = state.groups.flatMap { it.rows }
    LaunchedEffect(schedule) { schedule?.let(viewModel::ensurePeriod) }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "To assign " + MoneyFormatter.format(state.readyToAssign),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            TextButton(
                onClick = {
                    closeError = null
                    showCloseConfirm = true
                },
                enabled = schedule != null,
            ) { Text("Close period") }
        }
        LazyColumn(Modifier.fillMaxSize()) {
            item {
                Row(Modifier.padding(horizontal = 8.dp)) {
                    TextButton(onClick = onOpenGoals) { Text("Goals") }
                    TextButton(onClick = onOpenDebts) { Text("Debts") }
                }
            }
            if (state.groups.isEmpty()) {
                item {
                    Text(
                        "Wala pang laman. Add a category in Settings and your envelopes will show up here.",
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
                        Text(
                            group.type.label(),
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.semantics { heading() },
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            MoneyFormatter.format(group.total),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(group.rows, key = { it.category.id }) { row ->
                    EnvelopeRowItem(
                        row = row,
                        onClick = { assignTarget = row },
                        onMove = { moveTarget = row },
                        onCover = { coverTarget = row },
                    )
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

    moveTarget?.let { row ->
        MoveMoneyDialog(
            row = row,
            others = allRows.filter { it.category.id != row.category.id },
            viewModel = viewModel,
            onDismiss = { moveTarget = null },
        )
    }

    coverTarget?.let { row ->
        CoverOverspendDialog(
            row = row,
            others = allRows.filter { it.category.id != row.category.id },
            viewModel = viewModel,
            onDismiss = { coverTarget = null },
        )
    }

    if (showCloseConfirm) {
        AlertDialog(
            onDismissRequest = {
                showCloseConfirm = false
                closeError = null
            },
            title = { Text("Close period?") },
            text = {
                Column {
                    Text("Unspent spendable envelopes return to To assign.")
                    closeError?.let { message ->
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
                    enabled = schedule != null && !closeBusy,
                    onClick = {
                        val currentSchedule = schedule ?: return@TextButton
                        closeBusy = true
                        scope.launch {
                            try {
                                viewModel.closePeriod(currentSchedule)
                                    .onFailure {
                                        closeError = it.message ?: "Could not close the period. Check the period and try again."
                                    }
                                    .onSuccess {
                                        showCloseConfirm = false
                                        closeError = null
                                    }
                            } finally {
                                closeBusy = false
                            }
                        }
                    },
                ) { Text("Close period") }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showCloseConfirm = false
                        closeError = null
                    },
                ) { Text("Cancel") }
            },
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
private fun EnvelopeRowItem(
    row: EnvelopeRow,
    onClick: () -> Unit,
    onMove: () -> Unit,
    onCover: () -> Unit,
) {
    var menuExpanded by remember(row.category.id) { mutableStateOf(false) }
    Column {
        Column(
            Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .clickable(onClickLabel = "Assign money to ${row.category.name}", onClick = onClick)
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
                    modifier = Modifier.semantics {
                        contentDescription =
                            "Available ${MoneyFormatter.format(row.available)} in ${row.category.name}"
                    },
                )
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                ) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Actions for ${row.category.name}")
                }
                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                ) {
                    if (row.available.isNegative()) {
                        DropdownMenuItem(
                            text = { Text("Cover overspend") },
                            onClick = {
                                menuExpanded = false
                                onCover()
                            },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text("Move money") },
                        onClick = {
                            menuExpanded = false
                            onMove()
                        },
                    )
                }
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
    var busy by remember(row.category.id) { mutableStateOf(false) }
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
                enabled = amount != null && !busy,
                onClick = {
                    val parsed = amount ?: return@TextButton
                    busy = true
                    scope.launch {
                        try {
                            viewModel.assign(row.category.id, parsed)
                                .onFailure { error = it.message ?: "Could not assign the money. Check the amount and try again." }
                                .onSuccess { onDismiss() }
                        } finally {
                            busy = false
                        }
                    }
                },
            ) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun EnvelopePicker(
    label: String,
    options: List<EnvelopeRow>,
    selectedId: String?,
    onSelect: (String) -> Unit,
) {
    var expanded by remember(label, options) { mutableStateOf(false) }
    val selected = options.singleOrNull { it.category.id == selectedId }
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium)
        TextButton(onClick = { expanded = true }) {
            Text(selected?.category?.name ?: "Select envelope")
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.category.name) },
                    onClick = {
                        onSelect(option.category.id)
                        expanded = false
                    },
                )
            }
        }
    }
}

@Composable
private fun MoveMoneyDialog(
    row: EnvelopeRow,
    others: List<EnvelopeRow>,
    viewModel: PlanViewModel,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var targetId by remember(row.category.id) { mutableStateOf(others.firstOrNull()?.category?.id) }
    var text by remember(row.category.id) { mutableStateOf("") }
    var error by remember(row.category.id) { mutableStateOf<String?>(null) }
    var busy by remember(row.category.id) { mutableStateOf(false) }
    val amount = runCatching { Money.parse(text) }.getOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Move money from ${row.category.name}") },
        text = {
            Column {
                EnvelopePicker(
                    label = "To",
                    options = others,
                    selectedId = targetId,
                    onSelect = { targetId = it },
                )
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
                enabled = amount != null && targetId != null && !busy,
                onClick = {
                    val parsed = amount ?: return@TextButton
                    val target = targetId ?: return@TextButton
                    busy = true
                    scope.launch {
                        try {
                            viewModel.move(row.category.id, target, parsed)
                                .onFailure {
                                    error = it.message ?: "Could not move the money. Check the amount and envelope, then try again."
                                }
                                .onSuccess { onDismiss() }
                        } finally {
                            busy = false
                        }
                    }
                },
            ) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun CoverOverspendDialog(
    row: EnvelopeRow,
    others: List<EnvelopeRow>,
    viewModel: PlanViewModel,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var sourceId by remember(row.category.id) { mutableStateOf(others.firstOrNull()?.category?.id) }
    var error by remember(row.category.id) { mutableStateOf<String?>(null) }
    var busy by remember(row.category.id) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cover overspend in ${row.category.name}") },
        text = {
            Column {
                Text(
                    "Available " + MoneyFormatter.format(row.available),
                    color = MaterialTheme.colorScheme.error,
                )
                EnvelopePicker(
                    label = "From",
                    options = others,
                    selectedId = sourceId,
                    onSelect = { sourceId = it },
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
                enabled = sourceId != null && !busy,
                onClick = {
                    val source = sourceId ?: return@TextButton
                    busy = true
                    scope.launch {
                        try {
                            viewModel.resolveOverspend(row.category.id, source)
                                .onFailure {
                                    error = it.message ?: "Could not cover the overspend. Choose another envelope and try again."
                                }
                                .onSuccess { onDismiss() }
                        } finally {
                            busy = false
                        }
                    }
                },
            ) { Text("Apply") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}