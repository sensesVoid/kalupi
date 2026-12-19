package id.kalupi.data

import android.content.SharedPreferences
import id.kalupi.model.LlmProvider
import id.kalupi.model.LlmSettings
import id.kalupi.security.SecretStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

private const val KEY_BASE_URL = "base_url"
private const val KEY_MODEL = "model"
private const val KEY_API_KEY = "llm_api_key"

class LlmSettingsRepository(
    private val secretStore: SecretStore,
    private val sharedPrefs: SharedPreferences,
) {
    private val _state = MutableStateFlow(load())

    fun observe(): Flow<LlmSettings?> = _state

    suspend fun save(provider: LlmProvider, apiKey: String) {
        // Reject before writing anything, so a blank key never overwrites the stored one.
        require(apiKey.isNotBlank()) { "API key is required" }
        sharedPrefs.edit()
            .putString(KEY_BASE_URL, provider.baseUrl)
            .putString(KEY_MODEL, provider.model)
            .apply()
        secretStore.put(KEY_API_KEY, apiKey)
        _state.value = LlmSettings(provider, hasKey = true)
    }

    suspend fun clear() {
        sharedPrefs.edit()
            .remove(KEY_BASE_URL)
            .remove(KEY_MODEL)
            .remove(KEY_API_KEY)
            .apply()
        secretStore.remove(KEY_API_KEY)
        _state.value = null
    }

    private fun load(): LlmSettings? {
        val baseUrl = sharedPrefs.getString(KEY_BASE_URL, null) ?: return null
        val model = sharedPrefs.getString(KEY_MODEL, null) ?: return null
        val hasKey = secretStore.get(KEY_API_KEY) != null
        return LlmSettings(LlmProvider(baseUrl, model), hasKey)
    }
}
