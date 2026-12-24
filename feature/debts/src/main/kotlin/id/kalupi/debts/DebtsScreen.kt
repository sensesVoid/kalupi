package id.kalupi.debts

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
import id.kalupi.domain.debt.DebtProjection
import id.kalupi.domain.debt.DebtProjector
import id.kalupi.model.Debt
import id.kalupi.model.Money
import id.kalupi.model.MoneyFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun DebtsRoute(viewModel: DebtsViewModel, onOpenPlan: () -> Unit) {
    DisposableEffect(viewModel) { onDispose { viewModel.close() } }
    DebtsScreen(viewModel, onOpenPlan)
}

@Composable
private fun DebtsScreen(viewModel: DebtsViewModel, onOpenPlan: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var termsFor by remember { mutableStateOf<CreditLineRow?>(null) }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onOpenPlan) { Text("Back to Plan") }
            Text(
                "Debts",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 8.dp).semantics { heading() },
            )
        }
        if (state.creditLines.isEmpty() && state.termLoans.isEmpty()) {
            Text(
                "Wala pang debts. Add a credit card account in Settings, or a term loan here, and it will show up here.",
                Modifier.padding(24.dp),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyColumn(Modifier.fillMaxSize()) {
            items(state.creditLines, key = { it.accountId }) { row ->
                DebtRow(
                    name = row.accountName,
                    balance = row.balance,
                    projection = row.projection,
                    hint = if (row.needsTerms) "Set terms to see a projection" else null,
                    onClick = { termsFor = row },
                )
            }
            items(state.termLoans, key = { it.debt.id }) { row ->
                DebtRow(
                    name = row.debt.name,
                    balance = row.balance,
                    projection = row.projection,
                    hint = null,
                    onClick = null,
                )
            }
        }
    }

    termsFor?.let { row ->
        TermsDialog(
            row = row,
            viewModel = viewModel,
            onDismiss = { termsFor = null },
        )
    }
}

@Composable
private fun DebtRow(
    name: String,
    balance: Money,
    projection: DebtProjection?,
    hint: String?,
    onClick: (() -> Unit)?,
) {
    // A null onClick means the row does nothing (term loans): no clickable semantics for a dead action.
    val rowModifier = Modifier
        .fillMaxWidth()
        .defaultMinSize(minHeight = 48.dp)
        .then(if (onClick != null) Modifier.clickable(onClickLabel = "Set terms for $name", onClick = onClick) else Modifier)
        .padding(horizontal = 16.dp, vertical = 12.dp)
    Column(
        rowModifier,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f))
            Text(
                MoneyFormatter.format(balance),
                color = if (balance.isNegative()) {
                    MaterialTheme.colorScheme.error
                } else {
                    MaterialTheme.colorScheme.onSurface
                },
                modifier = Modifier.semantics {
                    contentDescription = "Balance ${MoneyFormatter.format(balance)} for $name"
                },
            )
        }
        Text(
            hint ?: projectionLine(projection),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

private fun projectionLine(projection: DebtProjection?): String {
    if (projection == null) return "No projection yet"
    if (projection.monthsToClear == DebtProjector.UNPAYABLE) return "The payment does not cover the interest"
    return "Clears in ${projection.monthsToClear} months · ${MoneyFormatter.format(projection.totalInterest)} interest"
}

@Composable
private fun TermsDialog(row: CreditLineRow, viewModel: DebtsViewModel, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var rateText by remember(row.accountId) {
        mutableStateOf(row.debt?.annualRate?.let(::formatRateBps).orEmpty())
    }
    var minimumText by remember(row.accountId) {
        mutableStateOf(row.debt?.minimumPayment?.let(MoneyFormatter::format).orEmpty())
    }
    var dueDayText by remember(row.accountId) {
        mutableStateOf(row.debt?.dueDay?.toString().orEmpty())
    }
    var error by remember(row.accountId) { mutableStateOf<String?>(null) }
    var busy by remember(row.accountId) { mutableStateOf(false) }

    val rateBps = if (rateText.isBlank()) null else parseRateBps(rateText)
    val rateValid = rateText.isBlank() || rateBps != null
    val minimum = runCatching { Money.parse(minimumText) }.getOrNull()
    val dueDay = dueDayText.trim().toIntOrNull()
    val dueDayValid = dueDay != null && dueDay in 1..31
    val isValid = rateValid && minimum != null && dueDayValid

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Terms for ${row.accountName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = rateText,
                    onValueChange = { rateText = it },
                    label = { Text("Annual rate (%)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = !rateValid,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = minimumText,
                    onValueChange = { minimumText = it },
                    label = { Text("Minimum payment") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = dueDayText,
                    onValueChange = { dueDayText = it },
                    label = { Text("Due day (1-31)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = dueDayText.isNotBlank() && !dueDayValid,
                    singleLine = true,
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
                    val minimumValue = minimum ?: return@TextButton
                    val day = dueDay ?: return@TextButton
                    busy = true
                    scope.launch {
                        try {
                            viewModel.addOrUpdate(
                                Debt(
                                    id = row.debtId,
                                    name = row.debt?.name ?: row.accountName,
                                    isCreditLine = true,
                                    openingBalance = null,
                                    annualRate = rateBps,
                                    termPeriods = null,
                                    fixedPayment = null,
                                    minimumPayment = minimumValue,
                                    dueDay = day,
                                ),
                            )
                            onDismiss()
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            error = e.message ?: "Could not save the terms. Check the rate, payment and due day, then try again."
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

// 2999 bps <-> "29.99"; integer maths keeps the rate exact.
private fun formatRateBps(bps: Int): String = "${bps / 100}.${(bps % 100).toString().padStart(2, '0')}"

private fun parseRateBps(text: String): Int? {
    val cleaned = text.trim().removeSuffix("%").trim()
    if (cleaned.isEmpty()) return null
    val parts = cleaned.split('.')
    if (parts.size > 2) return null
    val whole = parts[0].toIntOrNull() ?: return null
    val fraction = parts.getOrNull(1).orEmpty()
    if (whole < 0 || fraction.length > 2 || !fraction.all { it.isDigit() }) return null
    return whole * 100 + fraction.padEnd(2, '0').toInt()
}
