package id.kalupi.data.ai

import id.kalupi.domain.ai.LlmClient
import id.kalupi.domain.ai.LlmException
import id.kalupi.domain.ai.LlmMessage
import id.kalupi.domain.ai.LlmRole
import id.kalupi.model.LlmProvider
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

private const val TIMEOUT_MS = 20_000

// OpenAI, OpenRouter and Ollama share this wire shape (decision A3).
// shortcut: no retries — a failed call surfaces to the caller, who may ask again.
class OpenAiCompatibleClient(
    private val provider: LlmProvider,
    private val apiKey: String,
    private val baseUrl: String = provider.baseUrl,
) : LlmClient {

    override suspend fun complete(messages: List<LlmMessage>): String = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            connection = (URL("$baseUrl/chat/completions").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                doOutput = true
                setRequestProperty("Authorization", "Bearer $apiKey")
                setRequestProperty("Content-Type", "application/json")
            }
            connection.outputStream.use { it.write(requestBody(messages).toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val text = readBody(connection, status)
            if (status !in 200..299) {
                throw LlmException(status, providerErrorMessage(text) ?: connection.responseMessage ?: "HTTP $status")
            }
            parseContent(text, status)
        } catch (e: CancellationException) {
            throw e
        } catch (e: LlmException) {
            throw e
        } catch (e: Exception) {
            throw LlmException(null, "request to the provider failed: ${e.message}", e)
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

    private fun readBody(connection: HttpURLConnection, status: Int): String {
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        return stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
    }

    private fun parseContent(bodyText: String, status: Int): String = try {
        JSONObject(bodyText)
            .getJSONArray("choices").getJSONObject(0)
            .getJSONObject("message").getString("content")
    } catch (e: JSONException) {
        throw LlmException(status, "the provider returned an unreadable response", e)
    }

    private fun providerErrorMessage(bodyText: String): String? = try {
        JSONObject(bodyText).optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
    } catch (e: JSONException) {
        null
    }
}
