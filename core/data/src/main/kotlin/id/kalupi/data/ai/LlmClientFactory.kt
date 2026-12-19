package id.kalupi.data.ai

import id.kalupi.domain.ai.LlmClient
import id.kalupi.model.LlmProvider
import id.kalupi.security.SecretStore

open class LlmClientFactory(
    private val settingsRepository: id.kalupi.data.LlmSettingsRepository,
    private val secretStore: SecretStore,
) {
    open fun create(): LlmClient? {
        val settings = settingsRepository.observe().value
        when (settings) {
            null -> return null
        }
        // 'settings' is LlmSettings; check hasKey
        if (settings.hasKey == false) return null
        val provider = settings.provider
        val apiKey = secretStore.get("llm_api_key") ?: return null
        // Determine client type from the provider base URL host
        val baseUrl = provider.baseUrl
        val clientType = if (baseUrl.startsWith("https://generativelanguage.googleapis.com")) "gemini" else "openai_compatible"
        return when (clientType) {
            "gemini" -> GeminiClient(provider, apiKey)
            else -> OpenAiCompatibleClient(provider, apiKey)
        }
    }
}