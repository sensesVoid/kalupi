package id.kalupi.transactions

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun AddTransactionSheet(onDismiss: () -> Unit) {
    Column(Modifier.padding(24.dp)) {
        Text("Add a transaction", style = MaterialTheme.typography.titleLarge)
        TextButton(onClick = onDismiss) { Text("Close") }
    }
}