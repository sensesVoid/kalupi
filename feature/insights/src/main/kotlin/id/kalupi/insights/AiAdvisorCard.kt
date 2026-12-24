package id.kalupi.insights

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import id.kalupi.domain.ai.AiAction
import id.kalupi.domain.ai.AiSuggestion
import id.kalupi.model.MoneyFormatter

/**
 * The advisor card: states from [AiAdvisorState] and user intents as callbacks.
 * Any money action is confirmed before [onApply] is called - the AI never writes by itself.
 */
@Composable
fun AiAdvisorCard(
    state: AiAdvisorState,
    onAnalyze: () -> Unit,
    onGiveConsent: () -> Unit,
    onDismiss: () -> Unit,
    onApply: (AiSuggestion) -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                "AI advisor",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            when (state) {
                AiAdvisorState.Idle -> IdleContent(onAnalyze)
                is AiAdvisorState.SetupNeeded -> SetupContent(state.message)
                AiAdvisorState.ConsentNeeded -> ConsentContent(onGiveConsent, onDismiss)
                AiAdvisorState.Analyzing -> AnalyzingContent()
                is AiAdvisorState.Suggestions -> SuggestionsContent(state.list, onApply, onDismiss)
                is AiAdvisorState.Error -> ErrorContent(state.message, onAnalyze)
            }
        }
    }
}

@Composable
private fun IdleContent(onAnalyze: () -> Unit) {
    Button(onClick = onAnalyze) { Text("Analyze my budget") }
    Text(
        "Requests are billed by your AI provider.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun SetupContent(message: String) {
    Text(message, style = MaterialTheme.typography.bodyMedium)
    Text(
        "Open Settings > AI provider to add your key.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ConsentContent(onGiveConsent: () -> Unit, onDismiss: () -> Unit) {
    Text(
        "Send a summary of your budget - figures and envelope names - to the provider " +
            "you configured? Your API key stays on this device.",
        style = MaterialTheme.typography.bodyMedium,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onGiveConsent) { Text("Allow") }
        TextButton(onClick = onDismiss) { Text("Not now") }
    }
}

@Composable
private fun AnalyzingContent() {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CircularProgressIndicator(Modifier.size(20.dp))
        Text("Analyzing your budget...", style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun SuggestionsContent(
    suggestions: List<AiSuggestion>,
    onApply: (AiSuggestion) -> Unit,
    onDismiss: () -> Unit,
) {
    var pending by remember { mutableStateOf<AiSuggestion?>(null) }
    if (suggestions.isEmpty()) {
        Text("Nothing to change - your budget looks balanced.", style = MaterialTheme.typography.bodyMedium)
        TextButton(onClick = onDismiss) { Text("Done") }
    }
    suggestions.forEach { suggestion ->
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(suggestion.title, style = MaterialTheme.typography.titleSmall)
            Text(
                suggestion.rationale,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (suggestion.action == AiAction.None) {
                TextButton(onClick = onDismiss) { Text("Dismiss") }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(MoneyFormatter.format(suggestion.figure))
                    Button(onClick = { pending = suggestion }) { Text("Apply") }
                }
            }
        }
    }
    pending?.let { suggestion ->
        AlertDialog(
            onDismissRequest = { pending = null },
            title = { Text("Apply this suggestion?") },
            text = { Text("${suggestion.title}: ${suggestion.rationale}") },
            confirmButton = {
                TextButton(
                    onClick = {
                        pending = null
                        onApply(suggestion)
                    },
                ) { Text("Apply") }
            },
            dismissButton = {
                TextButton(onClick = { pending = null }) { Text("Cancel") }
            },
        )
    }
}

@Composable
private fun ErrorContent(message: String, onRetry: () -> Unit) {
    Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
    Button(onClick = onRetry) { Text("Try again") }
}
