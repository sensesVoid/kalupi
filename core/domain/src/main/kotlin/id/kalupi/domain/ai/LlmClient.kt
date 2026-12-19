package id.kalupi.domain.ai

enum class LlmRole { SYSTEM, USER, ASSISTANT }

data class LlmMessage(val role: LlmRole, val content: String)

interface LlmClient {
    suspend fun complete(messages: List<LlmMessage>): String
}

class LlmException(val status: Int?, message: String, cause: Throwable? = null) : Exception(message, cause)
