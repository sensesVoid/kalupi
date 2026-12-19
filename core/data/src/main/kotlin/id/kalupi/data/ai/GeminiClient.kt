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

// shortcut: no retries — a failed call surfaces to the caller, who may ask again.
class GeminiClient(
    private val provider: LlmProvider,
    private val apiKey: String,
) : LlmClient {

    override suspend fun complete(messages: List<LlmMessage>): String {
        // Sending nothing would only earn a provider 400; fail typed and locally instead.
        if (messages.isEmpty()) {
            throw LlmException(null, "no messages to send")
        }
        return withContext(Dispatchers.IO) {
            var connection: HttpURLConnection? = null
            try {
                val url = "${provider.baseUrl}/v1beta/models/${encodeSegment(provider.model)}:generateContent"
                connection = (URL(url).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = TIMEOUT_MS
                    readTimeout = TIMEOUT_MS
                    doOutput = true
                    // A redirect must never replay the consented prompt (or the auth header) to another host.
                    instanceFollowRedirects = false
                    setRequestProperty("x-goog-api-key", apiKey)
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

    // A reply may split its text across parts (and carry non-text parts); join every text part.
    private fun parseContent(bodyText: String, status: Int): String = try {
        val parts = JSONObject(bodyText)
            .getJSONArray("candidates").getJSONObject(0)
            .getJSONObject("content")
            .getJSONArray("parts")
        val text = StringBuilder()
        for (index in 0 until parts.length()) {
            text.append(parts.getJSONObject(index).optString("text"))
        }
        if (text.isEmpty()) {
            throw LlmException(status, "the provider returned an unreadable response")
        }
        text.toString()
    } catch (e: JSONException) {
        throw LlmException(status, "the provider returned an unreadable response", e)
    }

    // Gemini nests the text under error.message; accept a plain-string error too, for symmetry.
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

    // Percent-encode everything outside the unreserved set, so a model id cannot break out of its segment.
    private fun encodeSegment(value: String): String {
        val hex = "0123456789ABCDEF"
        return buildString {
            for (byte in value.toByteArray(Charsets.UTF_8)) {
                val v = byte.toInt() and 0xFF
                val c = v.toChar()
                if (c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c == '-' || c == '.' || c == '_' || c == '~') {
                    append(c)
                } else {
                    append('%').append(hex[v shr 4]).append(hex[v and 0xF])
                }
            }
        }
    }
}
