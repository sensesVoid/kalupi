package id.kalupi.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import id.kalupi.model.Money
import id.kalupi.model.MoneyFormatter
import id.kalupi.model.TransactionKind
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterSheet(
    initial: ActivityFilter,
    accountNames: Map<String, String>,
    categoryNames: Map<String, String>,
    onApply: (ActivityFilter) -> Unit,
    onClear: () -> Unit,
    onDismiss: () -> Unit,
) {
    var dateFromText by remember { mutableStateOf(initial.dateFrom?.toString().orEmpty()) }
    var dateToText by remember { mutableStateOf(initial.dateTo?.toString().orEmpty()) }
    var minText by remember { mutableStateOf(initial.minAmount?.let(MoneyFormatter::format).orEmpty()) }
    var maxText by remember { mutableStateOf(initial.maxAmount?.let(MoneyFormatter::format).orEmpty()) }
    var categoryId by remember { mutableStateOf(initial.categoryId) }
    var accountId by remember { mutableStateOf(initial.accountId) }
    var kind by remember { mutableStateOf(initial.kind) }

    val dateFromParsed = parseDate(dateFromText)
    val dateToParsed = parseDate(dateToText)
    val minParsed = parseMoney(minText)
    val maxParsed = parseMoney(maxText)
    val dateFromValue = dateFromParsed.value
    val dateToValue = dateToParsed.value
    val minValue = minParsed.value
    val maxValue = maxParsed.value
    val dateRangeInvalid = dateFromValue != null && dateToValue != null && dateToValue.isBefore(dateFromValue)
    val amountRangeInvalid = minValue != null && maxValue != null && maxValue < minValue
    val isValid = dateFromParsed.valid && dateToParsed.valid && minParsed.valid && maxParsed.valid &&
        !dateRangeInvalid && !amountRangeInvalid

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                "Filter activity",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = dateFromText,
                    onValueChange = { dateFromText = it },
                    label = { Text("From (YYYY-MM-DD)") },
                    isError = !dateFromParsed.valid || dateRangeInvalid,
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = dateToText,
                    onValueChange = { dateToText = it },
                    label = { Text("To (YYYY-MM-DD)") },
                    isError = !dateToParsed.valid || dateRangeInvalid,
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = minText,
                    onValueChange = { minText = it },
                    label = { Text("Min amount") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = !minParsed.valid || amountRangeInvalid,
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
                OutlinedTextField(
                    value = maxText,
                    onValueChange = { maxText = it },
                    label = { Text("Max amount") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = !maxParsed.valid || amountRangeInvalid,
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }
            FilterDropdown(
                label = "Category",
                selectedLabel = categoryId?.let { categoryNames[it] ?: it } ?: "Any category",
                options = listOf(null to "Any category") +
                    categoryNames.entries.sortedBy { it.value }.map { it.key to it.value },
                onSelect = { categoryId = it },
            )
            FilterDropdown(
                label = "Account",
                selectedLabel = accountId?.let { accountNames[it] ?: it } ?: "Any account",
                options = listOf(null to "Any account") +
                    accountNames.entries.sortedBy { it.value }.map { it.key to it.value },
                onSelect = { accountId = it },
            )
            FilterDropdown(
                label = "Kind",
                selectedLabel = kind?.let(::kindLabel) ?: "Any kind",
                options = listOf(null to "Any kind") +
                    TransactionKind.entries.map { it.name to kindLabel(it) },
                onSelect = { name -> kind = name?.let(TransactionKind::valueOf) },
            )
            if (!isValid) {
                Text(
                    "Check the dates and amounts, then try again.",
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            Row(Modifier.fillMaxWidth()) {
                TextButton(onClick = onClear) { Text("Clear") }
                Spacer(Modifier.weight(1f))
                Button(
                    enabled = isValid,
                    onClick = {
                        onApply(
                            ActivityFilter(
                                dateFrom = dateFromParsed.value,
                                dateTo = dateToParsed.value,
                                minAmount = minParsed.value,
                                maxAmount = maxParsed.value,
                                categoryId = categoryId,
                                accountId = accountId,
                                kind = kind,
                            ),
                        )
                    },
                ) { Text("Apply") }
            }
        }
    }
}

private data class Parsed<T>(val value: T?, val valid: Boolean)

private fun parseDate(text: String): Parsed<LocalDate> {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return Parsed(null, valid = true)
    val parsed = runCatching { LocalDate.parse(trimmed) }.getOrNull()
    return Parsed(parsed, valid = parsed != null)
}

private fun parseMoney(text: String): Parsed<Money> {
    val trimmed = text.trim()
    if (trimmed.isEmpty()) return Parsed(null, valid = true)
    val parsed = runCatching { Money.parse(trimmed) }.getOrNull()
    return Parsed(parsed, valid = parsed != null)
}

private fun kindLabel(kind: TransactionKind): String =
    kind.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterDropdown(
    label: String,
    selectedLabel: String,
    options: List<Pair<String?, String>>,
    onSelect: (String?) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = selectedLabel,
            onValueChange = {},
            label = { Text(label) },
            readOnly = true,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (id, labelText) ->
                DropdownMenuItem(
                    text = { Text(labelText) },
                    onClick = {
                        onSelect(id)
                        expanded = false
                    },
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                )
            }
        }
    }
}
