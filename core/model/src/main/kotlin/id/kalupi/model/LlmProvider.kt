package id.kalupi.model

import java.net.URI

data class LlmProvider private constructor(
    val baseUrl: String,
    val model: String,
) {
    init {
        require(model.isNotBlank()) { "model must not be blank" }
        require(baseUrl.startsWith("http://") || baseUrl.startsWith("https://")) {
            "baseUrl must start with http:// or https://"
        }
        // A malformed URL has no usable host; runCatching folds the syntax error into the same rejection.
        require(runCatching { URI(baseUrl).host }.getOrNull() != null) { "baseUrl must have a host" }
    }

    companion object {
        fun create(baseUrl: String, model: String): LlmProvider =
            LlmProvider(baseUrl.trim().trimEnd('/'), model)
    }
}
