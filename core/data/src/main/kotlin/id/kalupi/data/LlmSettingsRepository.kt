package id.kalupi.data

import android.content.SharedPreferences
import id.kalupi.model.LlmProvider
import id.kalupi.model.LlmSettings
import id.kalupi.security.SecretStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

private const val KEY_BASE_URL = "base_url"
private const val KEY_MODEL = "model"
private const val KEY_API_KEY = "llm_api_key"

open class LlmSettingsRepository(
    private val secretStore: SecretStore,
    private val sharedPrefs: SharedPreferences,
) {
    private val _state = MutableStateFlow(load())

    open fun observe(): StateFlow<LlmSettings?> = _state.asStateFlow()

    open suspend fun save(provider: LlmProvider, apiKey: String) {
        // Reject before writing anything, so a blank key never overwrites the stored one.
        require(apiKey.isNotBlank()) { "API key is required" }
        sharedPrefs.edit()
            .putString(KEY_BASE_URL, provider.baseUrl)
            .putString(KEY_MODEL, provider.model)
            .apply()
        secretStore.put(KEY_API_KEY, apiKey)
        _state.value = LlmSettings(provider, hasKey = true)
    }

    open suspend fun clear() {
        sharedPrefs.edit()
            .remove(KEY_BASE_URL)
            .remove(KEY_MODEL)
            .remove(KEY_API_KEY)
            .apply()
        secretStore.remove(KEY_API_KEY)
        _state.value = null
    }

    // Corrupt prefs must not crash startup: an unparseable stored provider reads as unconfigured.
    private fun load(): LlmSettings? = runCatching {
        val baseUrl = sharedPrefs.getString(KEY_BASE_URL, null)
        val model = sharedPrefs.getString(KEY_MODEL, null)
        if (baseUrl == null || model == null) {
            null
        } else {
            LlmSettings(LlmProvider.create(baseUrl, model), secretStore.get(KEY_API_KEY) != null)
        }
    }.getOrNull()
}
