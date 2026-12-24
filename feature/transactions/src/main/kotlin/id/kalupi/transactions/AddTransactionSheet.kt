package id.kalupi.transactions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kalupi.model.Account
import id.kalupi.model.MoneyFormatter
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddTransactionSheet(viewModel: AddTransactionViewModel, onDismiss: () -> Unit) {
    DisposableEffect(viewModel) { onDispose { viewModel.close() } }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val focusRequester = remember { FocusRequester() }
    var saveError by remember { mutableStateOf<String?>(null) }

    // Dismissing mid-save would cancel the write with the sheet's scope; block it while saving.
    ModalBottomSheet(onDismissRequest = { if (!state.isSaving) onDismiss() }) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                if (state.isEditing) "Edit transaction" else "Add transaction",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            if (state.isTransferLocked) {
                Text(
                    "A transfer moves money between two accounts as a pair of rows.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    "Delete and re-add to change a transfer",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onDismiss) { Text("Close") }
            } else {
                // Inside the sheet content so the field's focus node is attached before requestFocus.
                LaunchedEffect(Unit) { focusRequester.requestFocus() }
                val amountInvalid = state.amountText.isNotBlank() && state.amount == null
                OutlinedTextField(
                    value = state.amountText,
                    onValueChange = viewModel::setAmount,
                    label = { Text("Amount") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    isError = amountInvalid,
                    supportingText = {
                        if (amountInvalid) {
                            Text("Enter a valid amount.", color = MaterialTheme.colorScheme.error)
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                )
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    AddAction.entries.forEachIndexed { index, action ->
                        SegmentedButton(
                            shape = SegmentedButtonDefaults.itemShape(index = index, count = AddAction.entries.size),
                            onClick = { viewModel.setAction(action) },
                            selected = state.action == action,
                        ) {
                            Text(action.label())
                        }
                    }
                }
                if (state.action == AddAction.EXPENSE) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        state.categories.forEach { category ->
                            FilterChip(
                                selected = category.id == state.categoryId,
                                onClick = {
                                    viewModel.setCategory(if (category.id == state.categoryId) null else category.id)
                                },
                                label = { Text(category.name) },
                                modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                            )
                        }
                    }
                }
                AccountDropdown(
                    label = "Account",
                    accounts = state.accounts,
                    selectedId = state.accountId,
                    onSelect = viewModel::setAccount,
                )
                if (state.action == AddAction.TRANSFER) {
                    AccountDropdown(
                        label = "To",
                        accounts = state.accounts,
                        selectedId = state.toAccountId,
                        onSelect = viewModel::setToAccount,
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { viewModel.setDate(state.date.minusDays(1)) }) { Text("−1 day") }
                    Text(
                        state.date.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy")),
                        Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                    )
                    TextButton(onClick = { viewModel.setDate(state.date.plusDays(1)) }) { Text("+1 day") }
                }
                if (state.noteVisible) {
                    OutlinedTextField(
                        value = state.note,
                        onValueChange = viewModel::setNote,
                        label = { Text("Note") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    TextButton(onClick = viewModel::revealNote) { Text("＋ Note") }
                }
                if (saveError != null) {
                    Text(
                        saveError.orEmpty(),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                Button(
                    enabled = state.canSave,
                    onClick = {
                        scope.launch {
                            saveError = null
                            try {
                                viewModel.save().fold(
                                    onSuccess = { onDismiss() },
                                    onFailure = {
                                        saveError = it.message ?:
                                            "Could not save the transaction. Check the amount, account and category, then try again."
                                    },
                                )
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                saveError = e.message ?:
                                    "Could not save the transaction. Check the amount, account and category, then try again."
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(if (state.isSaving) "Saving…" else "Save") }
            }
        }
    }
}

private fun AddAction.label(): String = when (this) {
    AddAction.EXPENSE -> "Expense"
    AddAction.INCOME -> "Income"
    AddAction.TRANSFER -> "Transfer"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountDropdown(
    label: String,
    accounts: List<Account>,
    selectedId: String?,
    onSelect: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = accounts.firstOrNull { it.id == selectedId }?.name ?: "Select account"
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
            accounts.forEach { account ->
                DropdownMenuItem(
                    text = { Text(account.name) },
                    onClick = {
                        onSelect(account.id)
                        expanded = false
                    },
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                )
            }
        }
    }
}
