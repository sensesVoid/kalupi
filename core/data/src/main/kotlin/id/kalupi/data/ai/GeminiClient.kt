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

// shortcut: no retries — a failed call surfaces to the caller, who may ask again.
class GeminiClient(
    private val provider: LlmProvider,
    private val apiKey: String,
    private val baseUrl: String = provider.baseUrl,
) : LlmClient {

    override suspend fun complete(messages: List<LlmMessage>): String = withContext(Dispatchers.IO) {
        var connection: HttpURLConnection? = null
        try {
            val url = "$baseUrl/v1beta/models/${provider.model}:generateContent"
            connection = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                doOutput = true
                setRequestProperty("x-goog-api-key", apiKey)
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

    // Gemini has no system role on this endpoint: system text is folded into the first user turn.
    private fun requestBody(messages: List<LlmMessage>): String {
        val systemText = messages.filter { it.role == LlmRole.SYSTEM }.joinToString("\n\n") { it.content }
        val contents = JSONArray()
        var folded = false
        messages.filter { it.role != LlmRole.SYSTEM }.forEach { message ->
            val role = if (message.role == LlmRole.ASSISTANT) "model" else "user"
            var text = message.content
            if (role == "user" && !folded && systemText.isNotBlank()) {
                text = "System instructions:\n$systemText\n\n$text"
                folded = true
            }
            contents.put(
                JSONObject().apply {
                    put("role", role)
                    put("parts", JSONArray().put(JSONObject().put("text", text)))
                },
            )
        }
        if (contents.length() == 0 && systemText.isNotBlank()) {
            contents.put(
                JSONObject().apply {
                    put("role", "user")
                    put("parts", JSONArray().put(JSONObject().put("text", "System instructions:\n$systemText")))
                },
            )
        }
        return JSONObject().put("contents", contents).toString()
    }

    private fun readBody(connection: HttpURLConnection, status: Int): String {
        val stream = if (status in 200..299) connection.inputStream else connection.errorStream
        return stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
    }

    private fun parseContent(bodyText: String, status: Int): String = try {
        JSONObject(bodyText)
            .getJSONArray("candidates").getJSONObject(0)
            .getJSONObject("content")
            .getJSONArray("parts").getJSONObject(0)
            .getString("text")
    } catch (e: JSONException) {
        throw LlmException(status, "the provider returned an unreadable response", e)
    }

    private fun providerErrorMessage(bodyText: String): String? = try {
        JSONObject(bodyText).optJSONObject("error")?.optString("message")?.takeIf { it.isNotBlank() }
    } catch (e: JSONException) {
        null
    }
}
