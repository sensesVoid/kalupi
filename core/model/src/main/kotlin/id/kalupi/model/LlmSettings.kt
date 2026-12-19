package id.kalupi.model

/**
 * LlmSettings carries the provider and a flag indicating whether an API key is configured.
 * The actual API key is never stored in this data class; it lives in SecretStore.
 */
data class LlmSettings(
    val provider: LlmProvider,
    val hasKey: Boolean
)
