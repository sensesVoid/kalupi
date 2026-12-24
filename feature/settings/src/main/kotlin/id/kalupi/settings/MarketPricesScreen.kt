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
import id.kalupi.data.MarketItem
import id.kalupi.model.MarketProduct
import id.kalupi.model.Money
import id.kalupi.model.MoneyFormatter
import kotlinx.coroutines.launch

@Composable
fun MarketPricesScreen(viewModel: MarketPricesViewModel, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val items by viewModel.state.collectAsStateWithLifecycle(initialValue = emptyList())
    var showAdd by remember { mutableStateOf(false) }
    var recordingFor by remember { mutableStateOf<MarketItem?>(null) }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("Back") }
            Text(
                "Market prices",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Spacer(Modifier.weight(1f))
            TextButton(onClick = { showAdd = true }) { Text("Add") }
        }
        if (items.isEmpty()) {
            Text(
                "Wala pang laman. Add a product, then record what it costs and the latest price will show up here.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        LazyColumn {
            items(items, key = { it.product.id }) { item ->
                ListItem(
                    headlineContent = { Text(item.product.name) },
                    supportingContent = {
                        Column {
                            Text("${item.product.category} · ${item.product.unit}")
                            Text(priceLine(item))
                            TextButton(onClick = { recordingFor = item }) { Text("Record price") }
                        }
                    },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (item.stale) {
                                FilterChip(
                                    selected = false,
                                    enabled = false,
                                    onClick = {},
                                    label = { Text("Stale") },
                                )
                            }
                            IconButton(
                                onClick = { scope.launch { viewModel.removeProduct(item.product.id) } },
                                modifier = Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp),
                            ) {
                                Icon(Icons.Filled.Delete, contentDescription = "Remove ${item.product.name}")
                            }
                        }
                    },
                )
                HorizontalDivider()
            }
        }
    }

    if (showAdd) {
        AddProductDialog(
            onDismiss = { showAdd = false },
            onAdd = { name, category, unit ->
                scope.launch { viewModel.addProduct(name, category, unit) }
                showAdd = false
            },
        )
    }

    recordingFor?.let { item ->
        RecordPriceDialog(
            product = item.product,
            onDismiss = { recordingFor = null },
            onRecord = { price, source ->
                scope.launch { viewModel.recordPrice(item.product.id, price, source) }
                recordingFor = null
            },
        )
    }
}

// Direction is words, never colour alone: up, down or the same as the previous observation.
private fun priceLine(item: MarketItem): String {
    val latest = item.latest ?: return "— No price yet"
    val previous = item.previous ?: return "${MoneyFormatter.format(latest)} per ${item.product.unit}"
    val direction = when {
        latest > previous -> "up"
        latest < previous -> "down"
        else -> "same"
    }
    return "${MoneyFormatter.format(latest)} per ${item.product.unit} · $direction from ${MoneyFormatter.format(previous)}"
}

@Composable
private fun AddProductDialog(
    onDismiss: () -> Unit,
    onAdd: (String, String, String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(MarketProduct.CATEGORIES.first()) }
    var unit by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New product") },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                )
                // The category picker follows the other settings screens: a scrolling chip row.
                Row(
                    Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    MarketProduct.CATEGORIES.forEach { candidate ->
                        FilterChip(
                            selected = category == candidate,
                            onClick = { category = candidate },
                            label = { Text(candidate) },
                            modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                        )
                    }
                }
                OutlinedTextField(
                    value = unit,
                    onValueChange = { unit = it },
                    label = { Text("Unit (e.g. kg, tray, litre)") },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && unit.isNotBlank(),
                onClick = { onAdd(name, category, unit) },
            ) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun RecordPriceDialog(
    product: MarketProduct,
    onDismiss: () -> Unit,
    onRecord: (Money, String) -> Unit,
) {
    var priceText by remember { mutableStateOf("") }
    var source by remember { mutableStateOf("Manual") }
    val parsed = runCatching { Money.parse(priceText) }.getOrNull()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Record price") },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("${product.name} per ${product.unit}")
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = it },
                    label = { Text("Price") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = source,
                    onValueChange = { source = it },
                    label = { Text("Source") },
                    singleLine = true,
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = parsed != null && parsed > Money.ZERO,
                onClick = { onRecord(checkNotNull(parsed), source) },
            ) { Text("Record") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
