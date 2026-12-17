package id.kalupi.transactions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kalupi.model.MoneyFormatter
import id.kalupi.model.SignRules
import java.time.format.DateTimeFormatter

@Composable
fun ActivityRoute(viewModel: ActivityViewModel) {
    DisposableEffect(viewModel) { onDispose { viewModel.close() } }
    ActivityScreen(viewModel)
}

@Composable
private fun ActivityScreen(viewModel: ActivityViewModel) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val error = state.error
    var showFilter by remember { mutableStateOf(false) }
    LaunchedEffect(viewModel) { viewModel.refresh() }

    LazyColumn(Modifier.fillMaxSize()) {
        item {
            TextButton(onClick = { showFilter = true }, modifier = Modifier.padding(horizontal = 8.dp)) {
                Text(if (state.filter.isActive) "Filter • Active" else "Filter")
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
                        "No transactions match this filter."
                    } else {
                        "No transactions yet. Add one with the + button."
                    },
                    Modifier.padding(24.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        state.groups.forEach { group ->
            stickyHeader(key = "day-${group.date}") { DayHeader(group) }
            items(group.rows, key = { it.transaction.id }) { row -> TransactionRow(row) }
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
        Text(
            group.date.format(DateTimeFormatter.ofPattern("EEE, MMM d")),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.weight(1f))
        Text(
            MoneyFormatter.format(group.total),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TransactionRow(row: ActivityRow) {
    val transaction = row.transaction
    val signed = transaction.amount * SignRules.direction(transaction.kind)
    val magnitude = if (signed.isNegative()) -signed else signed
    Column {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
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
            Text(
                text = (if (signed.isNegative()) "−" else "+") + MoneyFormatter.format(magnitude),
                textAlign = TextAlign.End,
                color = if (signed.isNegative()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}
