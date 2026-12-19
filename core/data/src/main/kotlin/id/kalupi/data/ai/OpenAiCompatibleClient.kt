package id.kalupi.data.ai

import id.kalupi.domain.ai.LlmClient
import id.kalupi.domain.ai.LlmException
import id.kalupi.domain.ai.LlmMessage
import id.kalupi.domain.ai.LlmRole
import id.kalupi.model.LlmProvider
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

private const val TIMEOUT_MS = 20_000
private const val MAX_RESPONSE_BYTES = 1_048_576

// OpenAI, OpenRouter and Ollama share this wire shape (decision A3).
// shortcut: no retries — a failed call surfaces to the caller, who may ask again.
class OpenAiCompatibleClient(
    private val provider: LlmProvider,
    private val apiKey: String,
) : LlmClient {

    override suspend fun complete(messages: List<LlmMessage>): String = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val url = "${provider.baseUrl}/chat/completions"
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                doOutput = true
                // A redirect must never replay the consented prompt (or the auth header) to another host.
                instanceFollowRedirects = false
                setRequestProperty("Authorization", "Bearer $apiKey")
                setRequestProperty("Content-Type", "application/json")
            }
            connection.outputStream.use { it.write(requestBody(messages).toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val text = readBody(connection, status)
            if (status !in 200..299) {
                val message = providerErrorMessage(text) ?: connection.responseMessage ?: "HTTP $status"
                throw LlmException(status, redact(message))
            }
            parseContent(text, status)
        } catch (e: CancellationException) {
            throw e
        } catch (e: LlmException) {
            throw e
        } catch (e: Exception) {
            throw LlmException(null, redact("request to the provider failed: ${e.message}"), e)
        } finally {
            connection?.disconnect()
        }
    }

    private fun requestBody(messages: List<LlmMessage>): String {
        val messagesJson = JSONArray()
        messages.forEach { message ->
            messagesJson.put(
                JSONObject().apply {
                    put("role", wireRole(message.role))
                    put("content", message.content)
                },
            )
        }
        return JSONObject().apply {
            put("model", provider.model)
            put("messages", messagesJson)
        }.toString()
    }

    private fun wireRole(role: LlmRole): String = when (role) {
        LlmRole.SYSTEM -> "system"
        LlmRole.USER -> "user"
        LlmRole.ASSISTANT -> "assistant"
    }

    // shortcut: responses over 1 MiB are rejected unreadable rather than read without bound.
    private fun readBody(connection: HttpURLConnection, status: Int): String {
        val stream = (if (status in 200..299) connection.inputStream else connection.errorStream) ?: return ""
        val buffer = ByteArray(8192)
        val out = ByteArrayOutputStream()
        var total = 0
        while (true) {
            val read = stream.read(buffer)
            if (read == -1) break
            total += read
            if (total > MAX_RESPONSE_BYTES) {
                throw LlmException(status, "the provider returned an unreadable response")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray().toString(Charsets.UTF_8)
    }

    private fun parseContent(bodyText: String, status: Int): String = try {
        JSONObject(bodyText)
            .getJSONArray("choices").getJSONObject(0)
            .getJSONObject("message").getString("content")
    } catch (e: JSONException) {
        throw LlmException(status, "the provider returned an unreadable response", e)
    }

    // OpenAI/OpenRouter nest the text under error.message; Ollama sends error as a plain string.
    private fun providerErrorMessage(bodyText: String): String? = try {
        when (val error = JSONObject(bodyText).opt("error")) {
            is JSONObject -> error.optString("message").takeIf { it.isNotBlank() }
            is String -> error.takeIf { it.isNotBlank() }
            else -> null
        }
    } catch (e: JSONException) {
        null
    }

    // The key belongs only in the auth header; keep it out of anything a caller might log.
    private fun redact(message: String?): String {
        val text = message.orEmpty()
        return if (apiKey.isBlank()) text else text.replace(apiKey, "***")
    }
}
