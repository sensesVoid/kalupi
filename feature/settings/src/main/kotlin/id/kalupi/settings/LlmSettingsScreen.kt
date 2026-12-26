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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
fun LlmSettingsScreen(viewModel: LlmSettingsViewModel, onBack: () -> Unit) {
    DisposableEffect(viewModel) { onDispose { viewModel.close() } }
    val state by viewModel.state.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("Back") }
            Text(
                "AI provider",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
        }
        Text(
            "When you ask for advice, Kalupi sends budget figures and envelope names to this " +
                "provider. Your API key stays on this device and is only sent to this provider.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            "Your provider may charge for API use; check its pricing before you save a key.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            viewModel.presets.forEach { preset ->
                FilterChip(
                    // Custom has an empty URL: no chip is highlighted while typing your own.
                    selected = preset.baseUrl.isNotEmpty() && state.baseUrl == preset.baseUrl,
                    onClick = { viewModel.onPreset(preset) },
                    label = { Text(preset.name) },
                    modifier = Modifier.defaultMinSize(minHeight = 48.dp),
                )
            }
        }
        OutlinedTextField(
            value = state.baseUrl,
            onValueChange = viewModel::onBaseUrl,
            label = { Text("Base URL") },
            singleLine = true,
            isError = state.errorField == LlmSettingsErrorField.BASE_URL,
            supportingText = if (state.errorField == LlmSettingsErrorField.BASE_URL) {
                { Text("Enter an https URL (http is allowed only for localhost)") }
            } else {
                null
            },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = state.model,
            onValueChange = viewModel::onModel,
            label = { Text("Model") },
            singleLine = true,
            isError = state.errorField == LlmSettingsErrorField.MODEL,
            supportingText = if (state.errorField == LlmSettingsErrorField.MODEL) {
                { Text("Enter the model name from your provider") }
            } else {
                null
            },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = state.apiKey,
            onValueChange = viewModel::onApiKey,
            label = { Text(if (state.hasKey) "API key (stored)" else "API key") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            singleLine = true,
            isError = state.errorField == LlmSettingsErrorField.API_KEY,
            supportingText = if (state.errorField == LlmSettingsErrorField.API_KEY) {
                { Text("Enter your API key") }
            } else {
                null
            },
            modifier = Modifier.fillMaxWidth(),
        )
        if (state.hasKey) {
            Text(
                "A key is stored on this device. Enter a new one to replace it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        state.error?.let { message ->
            Text(
                message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Spacer(Modifier.weight(1f))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            if (state.isConfigured) {
                TextButton(onClick = viewModel::clear) { Text("Clear") }
                Spacer(Modifier.width(8.dp))
            }
            Button(onClick = viewModel::save) { Text("Save provider") }
        }
    }
}
