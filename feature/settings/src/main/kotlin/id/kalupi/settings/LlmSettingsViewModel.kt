package id.kalupi.settings

import id.kalupi.data.LlmSettingsRepository
import id.kalupi.model.LlmProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class LlmSettingsUiState(
    val baseUrl: String = "",
    val model: String = "",
    val apiKey: String = "",
    val hasKey: Boolean = false,
    val error: String? = null,
)

// A preset only fills the base URL; the user still picks the model and key.
data class LlmPreset(val name: String, val baseUrl: String)

class LlmSettingsViewModel(
    private val repository: LlmSettingsRepository,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    val presets: List<LlmPreset> = listOf(
        LlmPreset("Gemini", "https://generativelanguage.googleapis.com"),
        LlmPreset("OpenAI", "https://api.openai.com/v1"),
        LlmPreset("OpenRouter", "https://openrouter.ai/api/v1"),
        LlmPreset("Ollama", "http://localhost:11434/v1"),
        LlmPreset("Custom", ""),
    )

    private val _state = MutableStateFlow(LlmSettingsUiState())
    val state: StateFlow<LlmSettingsUiState> = _state.asStateFlow()

    init {
        scope.launch {
            repository.observe().collect { settings ->
                _state.update { current ->
                    if (settings == null) {
                        current.copy(hasKey = false)
                    } else {
                        // The editor shows the saved provider; the key field clears after a save.
                        current.copy(
                            baseUrl = settings.provider.baseUrl,
                            model = settings.provider.model,
                            apiKey = "",
                            hasKey = settings.hasKey,
                            error = null,
                        )
                    }
                }
            }
        }
    }

    fun close() {
        scope.cancel()
    }

    fun onPreset(preset: LlmPreset) {
        _state.update { it.copy(baseUrl = preset.baseUrl, error = null) }
    }

    fun onBaseUrl(value: String) {
        _state.update { it.copy(baseUrl = value, error = null) }
    }

    fun onModel(value: String) {
        _state.update { it.copy(model = value, error = null) }
    }

    fun onApiKey(value: String) {
        _state.update { it.copy(apiKey = value, error = null) }
    }

    fun save() {
        val current = _state.value
        val provider = try {
            LlmProvider.create(current.baseUrl, current.model)
        } catch (e: IllegalArgumentException) {
            _state.update { it.copy(error = e.message) }
            return
        }
        if (current.apiKey.isBlank()) {
            _state.update { it.copy(error = "API key is required") }
            return
        }
        scope.launch {
            try {
                repository.save(provider, current.apiKey)
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                _state.update { it.copy(error = e.message) }
            }
        }
    }

    fun clear() {
        scope.launch {
            repository.clear()
            _state.update { LlmSettingsUiState() }
        }
    }
}
