package id.kalupi.model

import java.net.URI

data class LlmProvider private constructor(
    val baseUrl: String,
    val model: String,
) {
    init {
        require(model.isNotBlank()) { "model must not be blank" }
        require(baseUrl.startsWith("http://") || baseUrl.startsWith("https://")) {
            "baseUrl must start with https:// (or http:// for localhost)"
        }
        // A malformed URL has no usable host; runCatching folds the syntax error into the same rejection.
        val uri = runCatching { URI(baseUrl) }.getOrNull()
        require(uri?.host != null) { "baseUrl must have a host" }
        // The API key travels in a request header: never over cleartext to a remote host.
        if (uri.scheme.equals("http", ignoreCase = true)) {
            require(isLoopbackHost(uri.host)) {
                "baseUrl must use https:// except for localhost"
            }
        }
    }

    companion object {
        // Loopback only: localhost, ::1 and any 127.0.0.0/8 address.
        private val LOOPBACK_V4 = Regex("""^127(\.\d{1,3}){3}$""")

        private fun isLoopbackHost(host: String): Boolean {
            val lower = host.lowercase()
            return lower == "localhost" || lower == "::1" || lower == "[::1]" ||
                LOOPBACK_V4.matches(lower)
        }

        fun create(baseUrl: String, model: String): LlmProvider =
            LlmProvider(baseUrl.trim().trimEnd('/'), model)
    }
}
