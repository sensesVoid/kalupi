package id.kalupi.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kalupi.model.EnvelopeType
import id.kalupi.model.Money
import id.kalupi.model.MoneyFormatter
import java.time.LocalDate
import kotlinx.coroutines.launch

@Composable
fun CategoriesScreen(viewModel: CategoriesViewModel, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsStateWithLifecycle(initialValue = CategoriesUiState(emptyList()))
    var showAdd by remember { mutableStateOf(false) }
    var archiveError by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("Back") }
            Text(
                "Categories",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { showAdd = true }) { Text("Add") }
        }
        if (state.categories.isEmpty()) {
            Text(
                "Wala pang laman. Add a category here and it will show up as an envelope.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyColumn {
            items(state.categories, key = { it.category.id }) { row ->
                ListItem(
                    headlineContent = { Text(row.category.name) },
                    supportingContent = { Text(row.category.envelopeType.name.lowercase().replace('_', ' ')) },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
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
                                enabled = row.available.isZero(),
                                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                                onClick = {
                                    scope.launch {
                                        viewModel.archive(row.category.id)
                                            .onFailure {
                                                archiveError = it.message ?:
                                                    "This envelope could not be archived. Its available amount may not be zero yet. " +
                                                        "Bring it to zero and try again."
                                            }
                                    }
                                },
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Archive ${row.category.name}")
                            }
                        }
                    },
                )
                HorizontalDivider()
            }
        }
    }

    if (showAdd) {
        AddCategoryDialog(
            onDismiss = { showAdd = false },
            onAdd = { name, type, group, rollover, target, date ->
                scope.launch { viewModel.add(name, type, group, rollover, target, date) }
                showAdd = false
            },
        )
    }

    archiveError?.let { message ->
        AlertDialog(
            onDismissRequest = { archiveError = null },
            title = { Text("Cannot archive") },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { archiveError = null }) { Text("OK") } },
        )
    }
}

@Composable
private fun AddCategoryDialog(
    onDismiss: () -> Unit,
    onAdd: (String, EnvelopeType, String, Boolean, Money?, LocalDate?) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(EnvelopeType.SPENDABLE) }
    var group by remember { mutableStateOf("Needs") }
    var rollover by remember { mutableStateOf(false) }
    var target by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    val goalDate = runCatching { LocalDate.parse(date) }.getOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New envelope") },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    EnvelopeType.entries.forEach { candidate ->
                        FilterChip(
                            selected = type == candidate,
                            onClick = { type = candidate },
                            label = { Text(candidate.name.lowercase().replace('_', ' ')) },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        )
                    }
                }
                OutlinedTextField(
                    value = group,
                    onValueChange = { group = it },
                    label = { Text("Group") },
                    singleLine = true,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Roll over")
                    Spacer(Modifier.weight(1f))
                    Switch(
                        checked = rollover,
                        onCheckedChange = { rollover = it },
                        modifier = Modifier
                            .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                            .semantics { contentDescription = "Roll over" },
                    )
                }
                if (type == EnvelopeType.GOAL) {
                    OutlinedTextField(
                        value = target,
                        onValueChange = { target = it },
                        label = { Text("Target amount") },
                        singleLine = true,
                    )
                    OutlinedTextField(
                        value = date,
                        onValueChange = { date = it },
                        label = { Text("Target date (YYYY-MM-DD)") },
                        singleLine = true,
                    )
                }
            }
        },
        confirmButton = {
            val goalReady = type != EnvelopeType.GOAL ||
                (runCatching { Money.parse(target) }.getOrNull() != null && goalDate != null)
            TextButton(
                enabled = name.isNotBlank() && goalReady,
                onClick = {
                    onAdd(
                        name.trim(),
                        type,
                        group.trim().ifEmpty { "Needs" },
                        rollover,
                        runCatching { Money.parse(target) }.getOrNull(),
                        goalDate,
                    )
                },
            ) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
