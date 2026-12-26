package id.kalupi.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.kalupi.domain.importing.DateFormat
import id.kalupi.domain.importing.SignRule
import id.kalupi.model.MoneyFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ImportRoute(viewModel: ImportViewModel, onBack: () -> Unit) {
    DisposableEffect(viewModel) { onDispose { viewModel.close() } }
    ImportScreen(viewModel, onBack)
}

@Composable
private fun ImportScreen(viewModel: ImportViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var fileError by remember { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        // Reading and parsing up to 16 MB must not block the main thread.
        scope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)
                        ?.use { stream -> readCsvText(stream) }
                        ?: error("the file could not be read")
                }
                fileError = null
                withContext(Dispatchers.Default) { viewModel.loadCsv(text) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val detail = (e.message ?: "The file could not be read").trimEnd('.')
                fileError = "$detail. Choose a CSV file and try again."
            }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TextButton(onClick = onBack) { Text("Back") }
            Text(
                "Import",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 8.dp).semantics { heading() },
            )
        }

        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { picker.launch(arrayOf("text/*", "text/comma-separated-values", "application/csv")) }) {
                Text("Choose CSV file")
            }
            fileError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            state.message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }

            if (state.headers.isNotEmpty()) {
                ColumnDropdown("Date column", state.headers, state.dateColumn, viewModel::setDateColumn)
                ColumnDropdown("Amount column", state.headers, state.amountColumn, viewModel::setAmountColumn)
                ColumnDropdown(
                    "Description column",
                    listOf("None") + state.headers,
                    state.descriptionColumn?.plus(1) ?: 0,
                    { index -> viewModel.setDescriptionColumn(if (index == 0) null else index - 1) },
                )
                OptionDropdown("Date format", DateFormat.entries.map { it.name to it }, state.dateFormat) {
                    viewModel.setDateFormat(it)
                }
                OptionDropdown("Sign", SignRule.entries.map { it.name to it }, state.signRule) {
                    viewModel.setSignRule(it)
                }
                OptionDropdown(
                    "Account",
                    state.accounts.map { it.name to it.id },
                    state.accountId,
                ) { viewModel.setAccount(it) }
                OptionDropdown(
                    "Category for spending",
                    state.categories.map { it.name to it.id },
                    state.categoryId,
                ) { viewModel.setCategory(it) }

                val importable = state.importable.size
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        enabled = importable > 0 && !state.isBusy,
                        onClick = viewModel::commit,
                    ) { Text("Import $importable transactions") }
                    if (state.lastBatchId != null) {
                        TextButton(enabled = !state.isBusy, onClick = viewModel::reverseLast) {
                            Text("Undo last import")
                        }
                    }
                }

                LazyColumn(Modifier.fillMaxWidth()) {
                    items(state.candidates, key = { "${it.date}-${it.amount.centavos}-${it.payee}" }) { candidate ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    candidate.payee.ifBlank { "(no payee)" },
                                    textDecoration = if (candidate.isDuplicate) TextDecoration.LineThrough else null,
                                )
                                Text(
                                    candidate.date.toString() +
                                        if (candidate.isDuplicate) " · duplicate, skipped" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(
                                MoneyFormatter.format(candidate.amount),
                                color = if (candidate.amount.isNegative()) {
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurface
                                },
                                modifier = Modifier.semantics {
                                    contentDescription = "Amount ${MoneyFormatter.format(candidate.amount)}"
                                },
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun ColumnDropdown(label: String, headers: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    OptionDropdown(
        label = label,
        options = headers.mapIndexed { index, header -> (header.ifBlank { "Column $index" }) to index },
        selected = selected,
        onSelect = onSelect,
    )
}

@Composable
private fun <T> OptionDropdown(label: String, options: List<Pair<String, T>>, selected: T?, onSelect: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = options.firstOrNull { it.second == selected }?.first ?: "Select"
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
            TextButton(onClick = { expanded = true }) { Text(selectedLabel) }
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { (text, value) ->
                DropdownMenuItem(
                    text = { Text(text) },
                    onClick = {
                        expanded = false
                        onSelect(value)
                    },
                )
            }
        }
    }
}
