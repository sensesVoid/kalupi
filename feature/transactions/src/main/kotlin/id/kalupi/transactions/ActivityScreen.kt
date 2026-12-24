package id.kalupi.transactions

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kalupi.model.MoneyFormatter
import id.kalupi.model.SignRules
import id.kalupi.model.Transaction
import id.kalupi.model.TransactionKind
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

@Composable
fun ActivityRoute(viewModel: ActivityViewModel, onOpenQuarantine: () -> Unit = {}) {
    // The ViewModel is hoisted in KalupiApp and lives for the app's lifetime (the edit sheet at
    // the root needs its editing state), so this route must NOT close it: closing cancels its
    // scope and the next visit would reuse a dead ViewModel. close() stays for test teardown.
    ActivityScreen(viewModel, onOpenQuarantine)
}

@Composable
private fun ActivityScreen(viewModel: ActivityViewModel, onOpenQuarantine: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val error = state.error
    var showFilter by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    LaunchedEffect(viewModel) { viewModel.refresh() }

    // Delete then offer undo: the snackbar action restores the exact row.
    fun deleteWithUndo(transaction: Transaction) {
        scope.launch {
            viewModel.delete(transaction)
            val result = snackbarHostState.showSnackbar(
                message = "Transaction deleted",
                actionLabel = "Undo",
            )
            if (result == SnackbarResult.ActionPerformed) {
                viewModel.undoDelete(transaction)
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Row {
                TextButton(onClick = { showFilter = true }, modifier = Modifier.padding(horizontal = 8.dp)) {
                    Text(if (state.filter.isActive) "Filter • Active" else "Filter")
                }
                // Leaner than a Settings row: the queue is reviewed next to the ledger it feeds.
                TextButton(onClick = onOpenQuarantine) { Text("Review notifications") }
            }
        }
        if (error != null) {
            item {
                Column(Modifier.padding(24.dp)) {
                    Text(
                        "Could not load transactions.",
                        color = MaterialTheme.colorScheme.error,
                    )
                    Text(
                        error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    TextButton(onClick = viewModel::retry) { Text("Retry") }
                }
            }
        }
        if (state.groups.isEmpty() && !state.isLoading && error == null) {
            item {
                Text(
                    if (state.filter.isActive) {
                        "Walang tugma sa filter. No transactions match this filter. " +
                            "Clear the filter to see everything again."
                    } else {
                        "Wala pang laman. Your transactions will show up here once you add one with the + button."
                    },
                    Modifier.padding(24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        state.groups.forEach { group ->
            stickyHeader(key = "day-${group.date}") { DayHeader(group) }
            items(group.rows, key = { it.transaction.id }) { row ->
                TransactionRow(
                    row = row,
                    onEdit = { viewModel.startEdit(row.transaction) },
                    onDelete = { deleteWithUndo(row.transaction) },
                )
            }
        }
        if (state.hasMore && error == null) {
            item {
                TextButton(
                    onClick = viewModel::loadMore,
                    enabled = !state.isLoading,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (state.isLoading) "Loading…" else "Load more")
                }
            }
        }
    }
    SnackbarHost(snackbarHostState, Modifier.align(Alignment.BottomCenter))
    }

    if (showFilter) {
        FilterSheet(
            initial = state.filter,
            accountNames = state.accountNames,
            categoryNames = state.categoryNames,
            onApply = { filter ->
                viewModel.setFilter(filter)
                showFilter = false
            },
            onClear = {
                viewModel.setFilter(ActivityFilter())
                showFilter = false
            },
            onDismiss = { showFilter = false },
        )
    }
}

@Composable
private fun DayHeader(group: DayGroup) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val dateLabel = group.date.format(DateTimeFormatter.ofPattern("EEE, MMM d"))
        Text(
            dateLabel,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { heading() },
        )
        Spacer(Modifier.weight(1f))
        Text(
            MoneyFormatter.format(group.total),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.semantics { contentDescription = "Total for $dateLabel: ${MoneyFormatter.format(group.total)}" },
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TransactionRow(row: ActivityRow, onEdit: () -> Unit, onDelete: () -> Unit) {
    val transaction = row.transaction
    val signed = transaction.amount * SignRules.direction(transaction.kind)
    val magnitude = if (signed.isNegative()) -signed else signed
    var menuOpen by remember { mutableStateOf(false) }
    Box {
        Column {
            Row(
                Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .combinedClickable(
                        onClick = {},
                        onLongClickLabel = "Show actions for ${transaction.payee.ifBlank { transaction.kind.name.lowercase() }}",
                        onLongClick = { menuOpen = true },
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(transaction.payee.ifBlank { transaction.kind.name.lowercase() })
                    Text(
                        listOfNotNull(row.categoryName, row.accountName).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.width(12.dp))
                val signedText = (if (signed.isNegative()) "−" else "+") + MoneyFormatter.format(magnitude)
                Text(
                    text = signedText,
                    textAlign = TextAlign.End,
                    color = if (signed.isNegative()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics {
                        contentDescription = "${transaction.kind.amountLabel()}, $signedText"
                    },
                )
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text("Edit") },
                onClick = {
                    menuOpen = false
                    onEdit()
                },
            )
            DropdownMenuItem(
                text = { Text("Delete") },
                onClick = {
                    menuOpen = false
                    onDelete()
                },
            )
        }
    }
}

// Word for the coloured amount, so the sign and kind are announced, never colour alone.
private fun TransactionKind.amountLabel(): String = when (this) {
    TransactionKind.EXPENSE -> "Expense"
    TransactionKind.INCOME -> "Income"
    TransactionKind.REFUND -> "Refund"
    TransactionKind.LOAN_PROCEEDS -> "Loan proceeds"
    TransactionKind.DEBT_PAYMENT -> "Debt payment"
    TransactionKind.TRANSFER_OUT -> "Transfer out"
    TransactionKind.TRANSFER_IN -> "Transfer in"
    TransactionKind.ADJUSTMENT_INCREASE -> "Adjustment increase"
    TransactionKind.ADJUSTMENT_DECREASE -> "Adjustment decrease"
}
