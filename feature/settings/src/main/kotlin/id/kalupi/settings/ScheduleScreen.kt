package id.kalupi.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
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
import id.kalupi.model.PayFrequency
import id.kalupi.model.PaySchedule
import kotlinx.coroutines.launch

@Composable
fun ScheduleScreen(viewModel: ScheduleViewModel, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val current by viewModel.schedule.collectAsStateWithLifecycle(initialValue = null)
    var frequency by remember(current) { mutableStateOf(current?.frequency ?: PayFrequency.SEMI_MONTHLY) }
    var anchor1 by remember(current) { mutableStateOf((current?.anchorDay1 ?: 15).toString()) }
    var anchor2 by remember(current) { mutableStateOf((current?.anchorDay2 ?: 30).toString()) }

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("Back") }
            Text(
                "Pay schedule",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
        }
        Text(
            "A budget period runs from one payday to the next.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            PayFrequency.entries.forEach { candidate ->
                FilterChip(
                    selected = frequency == candidate,
                    onClick = { frequency = candidate },
                    label = { Text(candidate.name.lowercase().replace('_', ' ')) },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                )
            }
        }
        if (frequency == PayFrequency.SEMI_MONTHLY || frequency == PayFrequency.MONTHLY) {
            OutlinedTextField(
                value = anchor1,
                onValueChange = { anchor1 = it.filter(Char::isDigit) },
                label = { Text("First payday (day of month)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
            )
        }
        if (frequency == PayFrequency.SEMI_MONTHLY) {
            OutlinedTextField(
                value = anchor2,
                onValueChange = { anchor2 = it.filter(Char::isDigit) },
                label = { Text("Second payday (day of month)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
            )
        }
        Spacer(Modifier.weight(1f))
        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                scope.launch {
                    viewModel.save(
                        frequency,
                        anchor1.toIntOrNull() ?: 1,
                        if (frequency == PayFrequency.SEMI_MONTHLY) anchor2.toIntOrNull() else null,
                    )
                }
            },
        ) { Text("Save schedule") }
    }
}

// Kept for callers that need the open period id without reading the database.
fun PaySchedule.isSemiMonthly(): Boolean = frequency == PayFrequency.SEMI_MONTHLY
