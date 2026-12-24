package id.kalupi.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kalupi.model.Account
import id.kalupi.model.Category
import id.kalupi.model.MoneyFormatter
import id.kalupi.model.QuarantineCandidate
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun QuarantineRoute(
    viewModel: QuarantineViewModel,
    categories: List<Category>,
    onBack: () -> Unit,
    defaultAccountId: String? = null,
) {
    DisposableEffect(viewModel) { onDispose { viewModel.close() } }
    QuarantineScreen(viewModel, categories, onBack, defaultAccountId)
}

@Composable
private fun QuarantineScreen(
    viewModel: QuarantineViewModel,
    categories: List<Category>,
    onBack: () -> Unit,
    defaultAccountId: String?,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var editRow by remember { mutableStateOf<QuarantineRow?>(null) }
    // Last-used account if it is still active, else the first active account.
    val effectiveDefaultAccountId = remember(state.accounts, defaultAccountId) {
        defaultAccountId?.takeIf { id -> state.accounts.any { it.id == id } }
            ?: state.accounts.firstOrNull()?.id
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) { Text("Back") }
            Text(
                "Review notifications",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 8.dp).semantics { heading() },
            )
        }
        state.error?.let { error ->
            Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp)) {
                Text(
                    "Could not load or update the review queue. Try again, or reopen this screen.",
                    color = MaterialTheme.colorScheme.error,
                )
                Text(
                    error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (state.rows.isEmpty()) {
            Text(
                "Wala pang naka-queue. Parsed bank and wallet notifications " +
                    "will show up here for you to confirm.",
                Modifier.padding(24.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(state.rows, key = { it.candidate.id }) { row ->
                QuarantineRowItem(
                    row = row,
                    categories = categories,
                    defaultAccountId = effectiveDefaultAccountId,
                    onConfirm = { categoryId, accountId ->
                        viewModel.confirm(row.candidate.id, categoryId, accountId)
                    },
                    onEdit = { editRow = row },
                    onIgnore = { viewModel.ignore(row.candidate.id) },
                )
            }
        }
    }

    editRow?.let { row ->
        QuarantineEditDialog(
            row = row,
            categories = categories,
            accounts = state.accounts,
            defaultAccountId = effectiveDefaultAccountId,
            onConfirm = { categoryId, accountId ->
                viewModel.confirm(row.candidate.id, categoryId, accountId)
            },
            onDismiss = { editRow = null },
        )
    }
}

@Composable
private fun QuarantineRowItem(
    row: QuarantineRow,
    categories: List<Category>,
    defaultAccountId: String?,
    onConfirm: (categoryId: String?, accountId: String) -> Unit,
    onEdit: () -> Unit,
    onIgnore: () -> Unit,
) {
    val learnedName = categories.firstOrNull { it.id == row.learnedCategoryId }?.name
    Column(
        Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            candidateLine(row.candidate),
            modifier = Modifier.semantics { contentDescription = candidateDescription(row.candidate) },
        )
        Text(
            learnedName?.let { "Category: $it" } ?: "No category learned yet — tap Edit to choose one",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                enabled = defaultAccountId != null && row.learnedCategoryId != null,
                onClick = {
                    if (defaultAccountId != null) {
                        onConfirm(row.learnedCategoryId, defaultAccountId)
                    }
                },
            ) { Text("Confirm") }
            TextButton(onClick = onEdit) { Text("Edit") }
            TextButton(onClick = onIgnore) { Text("Ignore") }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun QuarantineEditDialog(
    row: QuarantineRow,
    categories: List<Category>,
    accounts: List<Account>,
    defaultAccountId: String?,
    onConfirm: (categoryId: String?, accountId: String) -> Unit,
    onDismiss: () -> Unit,
) {
    var categoryId by remember(row.candidate.id) { mutableStateOf(row.learnedCategoryId) }
    var accountId by remember(row.candidate.id) { mutableStateOf(defaultAccountId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit notification") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(candidateLine(row.candidate))
                Text("Category", style = MaterialTheme.typography.labelLarge)
                if (categories.isEmpty()) {
                    Text(
                        "No categories yet. Add one in Settings first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        categories.forEach { category ->
                            FilterChip(
                                selected = category.id == categoryId,
                                onClick = { categoryId = category.id },
                                label = { Text(category.name) },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            )
                        }
                    }
                }
                Text("Account", style = MaterialTheme.typography.labelLarge)
                if (accounts.isEmpty()) {
                    Text(
                        "No active account. Add one in Settings first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        accounts.forEach { account ->
                            FilterChip(
                                selected = account.id == accountId,
                                onClick = { accountId = account.id },
                                label = { Text(account.name) },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = categoryId != null && accountId != null,
                onClick = {
                    val chosenAccountId = accountId
                    if (chosenAccountId != null) {
                        // shortcut: dialog closes on tap; a failed confirm keeps the row, error shows on the list.
                        onConfirm(categoryId, chosenAccountId)
                        onDismiss()
                    }
                },
            ) { Text("Confirm") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private fun candidateLine(candidate: QuarantineCandidate): String {
    val date = candidate.postedAt.atZone(ZoneId.systemDefault()).toLocalDate()
    val dateLabel = if (date == LocalDate.now()) {
        "today"
    } else {
        date.format(DateTimeFormatter.ofPattern("MMM d, yyyy"))
    }
    return "${MoneyFormatter.format(candidate.amount)} · ${candidate.merchant} · $dateLabel"
}

// Spoken form of the row: the amount gets its word label, not just its figure.
private fun candidateDescription(candidate: QuarantineCandidate): String {
    val date = candidate.postedAt.atZone(ZoneId.systemDefault()).toLocalDate()
    val dateLabel = if (date == LocalDate.now()) {
        "today"
    } else {
        date.format(DateTimeFormatter.ofPattern("MMM d, yyyy"))
    }
    return "Expense ${MoneyFormatter.format(candidate.amount)} from ${candidate.merchant} on $dateLabel"
}
