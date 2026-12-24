package id.kalupi.settings

import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kalupi.model.AccountType
import id.kalupi.model.Money
import id.kalupi.model.MoneyFormatter
import kotlinx.coroutines.launch

@Composable
fun AccountsScreen(viewModel: AccountsViewModel, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val state by viewModel.state.collectAsStateWithLifecycle(
        initialValue = AccountsUiState(emptyList(), canAdd = true),
    )
    var showAdd by remember { mutableStateOf(false) }
    var archiveError by remember { mutableStateOf<String?>(null) }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("Back") }
            Text(
                "Accounts",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { showAdd = true }) { Text("Add") }
        }
        if (state.accounts.isEmpty()) {
            Text(
                "Wala pang laman. Add your first account.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyColumn {
            items(state.accounts, key = { it.account.id }) { row ->
                ListItem(
                    headlineContent = { Text(row.account.name) },
                    supportingContent = { Text(row.account.type.label()) },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(MoneyFormatter.format(row.balance))
                            IconButton(
                                enabled = row.balance.isZero(),
                                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                                onClick = {
                                    scope.launch {
                                        viewModel.archive(row.account.id)
                                            .onFailure {
                                                archiveError = it.message ?:
                                                    "This account could not be archived. Its balance may not be zero yet. " +
                                                        "Bring it to zero and try again."
                                            }
                                    }
                                },
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Archive ${row.account.name}")
                            }
                        }
                    },
                )
                HorizontalDivider()
            }
        }
    }

    if (showAdd) {
        AddAccountDialog(
            onDismiss = { showAdd = false },
            onAdd = { name, type, opening ->
                scope.launch { viewModel.add(name, type, opening) }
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
private fun AddAccountDialog(onDismiss: () -> Unit, onAdd: (String, AccountType, Money) -> Unit) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(AccountType.CASH) }
    var opening by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New account") },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                )
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    AccountType.entries.forEach { candidate ->
                        FilterChip(
                            selected = type == candidate,
                            onClick = { type = candidate },
                            label = { Text(candidate.label()) },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        )
                    }
                }
                OutlinedTextField(
                    value = opening,
                    onValueChange = { opening = it },
                    label = { Text("Opening balance") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    val parsed = runCatching { Money.parse(if (opening.isBlank()) "0" else opening) }.getOrNull()
                    if (parsed != null) onAdd(name.trim(), type, parsed)
                },
            ) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

internal fun AccountType.label(): String = name.lowercase().replace('_', ' ')
