package id.kalupi.model

data class LlmProvider(
    var baseUrl: String,
    val model: String,
) {
    // var so init can store the normalized URL; callers only read it after construction.
    init {
        val trimmed = baseUrl.trim()
        require(trimmed.isNotBlank()) { "baseUrl must not be blank" }
        require(trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            "baseUrl must start with http:// or https://"
        }
        val normalized = trimmed.removeSuffix("/")
        require(normalized.isNotBlank()) { "baseUrl must not be blank" }
        baseUrl = normalized
        require(model.isNotBlank()) { "model must not be blank" }
    }

    companion object {
        fun create(baseUrl: String, model: String): LlmProvider = LlmProvider(baseUrl, model)
    }
}
