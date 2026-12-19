package id.kalupi.data.ai

import id.kalupi.domain.ai.LlmException
import id.kalupi.domain.ai.LlmMessage
import id.kalupi.domain.ai.LlmRole
import id.kalupi.model.LlmProvider
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Locale
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

// A local server stands in for the provider, JDK only: no new test dependency (decision A2).
// com.sun.net.httpserver is not on the Android unit-test compile classpath (android.jar),
// so this is a minimal ServerSocket HTTP/1.1 responder instead.
// Robolectric runs the real org.json here, as in every core:data test (house style).
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LlmClientsTest {

    private lateinit var server: FakeProviderServer

    @Before
    fun setUp() {
        server = FakeProviderServer()
    }

    @After
    fun tearDown() {
        server.close()
    }

    private val localBaseUrl: String
        get() = "http://127.0.0.1:${server.port}"

    private fun openAiClient(): OpenAiCompatibleClient =
        OpenAiCompatibleClient(LlmProvider.create(localBaseUrl, "test-model"), API_KEY)

    private fun geminiClient(): GeminiClient =
        GeminiClient(LlmProvider.create(localBaseUrl, "gemini-test-model"), API_KEY)

    // A port nothing listens on: bind ephemeral, then close so connections are refused.
    private fun refusedPort(): Int =
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { it.localPort }

    @Test
    fun `openai completion content is parsed`() = runBlocking {
        server.nextBody = SUCCESS_OPENAI
        val reply = openAiClient().complete(listOf(LlmMessage(LlmRole.USER, "Should I move money?")))
        assertEquals("ok", reply)
        assertEquals("POST", server.lastMethod)
        assertEquals("/chat/completions", server.lastPath)
    }

    @Test
    fun `openai request body carries the model and every message`() = runBlocking {
        server.nextBody = SUCCESS_OPENAI
        openAiClient().complete(
            listOf(
                LlmMessage(LlmRole.SYSTEM, "Be terse."),
                LlmMessage(LlmRole.USER, "What now?"),
                LlmMessage(LlmRole.ASSISTANT, "Earlier reply."),
            ),
        )
        val body = JSONObject(server.lastRequestBody!!)
        assertEquals("test-model", body.getString("model"))
        val messages = body.getJSONArray("messages")
        assertEquals(3, messages.length())
        assertEquals("system", messages.getJSONObject(0).getString("role"))
        assertEquals("Be terse.", messages.getJSONObject(0).getString("content"))
        assertEquals("user", messages.getJSONObject(1).getString("role"))
        assertEquals("What now?", messages.getJSONObject(1).getString("content"))
        assertEquals("assistant", messages.getJSONObject(2).getString("role"))
        assertEquals("Earlier reply.", messages.getJSONObject(2).getString("content"))
    }

    @Test
    fun `openai api key is in the authorization header and never in the request body`() = runBlocking {
        server.nextBody = SUCCESS_OPENAI
        openAiClient().complete(listOf(LlmMessage(LlmRole.USER, "hi")))
        assertEquals("Bearer $API_KEY", server.lastHeaders["authorization"])
        assertFalse(server.lastRequestBody!!.contains(API_KEY), "request body leaked the key: ${server.lastRequestBody}")
    }

    @Test
    fun `openai 401 throws LlmException with the status and the redacted provider message`() {
        server.nextStatus = 401
        server.nextBody = """{"error":{"message":"Incorrect API key provided: test-key.","type":"invalid_request_error"}}"""
        val thrown = assertThrows(LlmException::class.java) {
            runBlocking { openAiClient().complete(listOf(LlmMessage(LlmRole.USER, "hi"))) }
        }
        assertEquals(401, thrown.status)
        assertEquals("Incorrect API key provided: ***.", thrown.message)
        assertFalse(thrown.message.orEmpty().contains(API_KEY), "exception message leaked the key: ${thrown.message}")
    }

    @Test
    fun `openai malformed success body throws LlmException carrying the status`() {
        server.nextBody = "not json"
        val thrown = assertThrows(LlmException::class.java) {
            runBlocking { openAiClient().complete(listOf(LlmMessage(LlmRole.USER, "hi"))) }
        }
        assertEquals(200, thrown.status)
        assertTrue(thrown.message.orEmpty().contains("unreadable"), "message was: ${thrown.message}")
    }

    @Test
    fun `openai redirect is not followed and surfaces as LlmException 307`() {
        val target = FakeProviderServer()
        try {
            server.nextStatus = 307
            server.nextLocation = "http://127.0.0.1:${target.port}/chat/completions"
            val thrown = assertThrows(LlmException::class.java) {
                runBlocking { openAiClient().complete(listOf(LlmMessage(LlmRole.USER, "hi"))) }
            }
            assertEquals(307, thrown.status)
            assertEquals(0, target.requestCount)
            assertNull(target.lastMethod)
        } finally {
            target.close()
        }
    }

    @Test
    fun `openai string-shaped error body is used as the message`() {
        server.nextStatus = 404
        server.nextBody = """{"error":"model 'x' not found"}"""
        val thrown = assertThrows(LlmException::class.java) {
            runBlocking { openAiClient().complete(listOf(LlmMessage(LlmRole.USER, "hi"))) }
        }
        assertEquals(404, thrown.status)
        assertEquals("model 'x' not found", thrown.message)
    }

    @Test
    fun `openai non-2xx without a json error body falls back to the status line`() {
        server.nextStatus = 500
        server.nextBody = "boom"
        val thrown = assertThrows(LlmException::class.java) {
            runBlocking { openAiClient().complete(listOf(LlmMessage(LlmRole.USER, "hi"))) }
        }
        assertEquals(500, thrown.status)
        assertTrue(
            thrown.message.orEmpty().contains("Internal Server Error"),
            "message was: ${thrown.message}",
        )
    }

    @Test
    fun `openai connection refused throws LlmException with null status and a readable message`() {
        val client = OpenAiCompatibleClient(
            LlmProvider.create("http://127.0.0.1:${refusedPort()}", "test-model"),
            API_KEY,
        )
        val thrown = assertThrows(LlmException::class.java) {
            runBlocking { client.complete(listOf(LlmMessage(LlmRole.USER, "hi"))) }
        }
        assertNull(thrown.status)
        assertTrue(
            thrown.message.orEmpty().contains("request to the provider failed"),
            "message was: ${thrown.message}",
        )
    }

    @Test
    fun `openai oversize response body is unreadable`() {
        server.nextBody = "{\"choices\":[{\"message\":{\"content\":\"" + "x".repeat(1_048_577) + "\"}}]}"
        val thrown = assertThrows(LlmException::class.java) {
            runBlocking { openAiClient().complete(listOf(LlmMessage(LlmRole.USER, "hi"))) }
        }
        assertEquals(200, thrown.status)
        assertTrue(thrown.message.orEmpty().contains("unreadable"), "message was: ${thrown.message}")
    }

    @Test
    fun `gemini completion text is parsed`() = runBlocking {
        server.nextBody = SUCCESS_GEMINI
        val reply = geminiClient().complete(listOf(LlmMessage(LlmRole.USER, "hi")))
        assertEquals("ok", reply)
        assertEquals("POST", server.lastMethod)
        assertEquals("/v1beta/models/gemini-test-model:generateContent", server.lastPath)
    }

    @Test
    fun `gemini request folds system into the first user turn and maps assistant to model`() = runBlocking {
        server.nextBody = SUCCESS_GEMINI
        geminiClient().complete(
            listOf(
                LlmMessage(LlmRole.SYSTEM, "Be terse."),
                LlmMessage(LlmRole.USER, "What now?"),
                LlmMessage(LlmRole.ASSISTANT, "Earlier reply."),
                LlmMessage(LlmRole.USER, "And next?"),
            ),
        )
        val contents = JSONObject(server.lastRequestBody!!).getJSONArray("contents")
        assertEquals(3, contents.length())
        val first = contents.getJSONObject(0)
        assertEquals("user", first.getString("role"))
        val firstText = first.getJSONArray("parts").getJSONObject(0).getString("text")
        assertTrue(firstText.contains("System instructions:"), "first turn was: $firstText")
        assertTrue(firstText.contains("Be terse."))
        assertTrue(firstText.contains("What now?"))
        val second = contents.getJSONObject(1)
        assertEquals("model", second.getString("role"))
        assertEquals("Earlier reply.", second.getJSONArray("parts").getJSONObject(0).getString("text"))
        assertEquals("user", contents.getJSONObject(2).getString("role"))
        assertEquals("And next?", contents.getJSONObject(2).getJSONArray("parts").getJSONObject(0).getString("text"))
    }

    @Test
    fun `gemini api key is in x-goog-api-key and never in the request body`() = runBlocking {
        server.nextBody = SUCCESS_GEMINI
        geminiClient().complete(listOf(LlmMessage(LlmRole.USER, "hi")))
        assertEquals(API_KEY, server.lastHeaders["x-goog-api-key"])
        assertFalse(server.lastRequestBody!!.contains(API_KEY), "request body leaked the key: ${server.lastRequestBody}")
    }

    @Test
    fun `gemini 401 throws LlmException with the status and the redacted provider message`() {
        server.nextStatus = 401
        server.nextBody = """{"error":{"code":401,"message":"API key test-key not valid.","status":"UNAUTHENTICATED"}}"""
        val thrown = assertThrows(LlmException::class.java) {
            runBlocking { geminiClient().complete(listOf(LlmMessage(LlmRole.USER, "hi"))) }
        }
        assertEquals(401, thrown.status)
        assertEquals("API key *** not valid.", thrown.message)
        assertFalse(thrown.message.orEmpty().contains(API_KEY), "exception message leaked the key: ${thrown.message}")
    }

    @Test
    fun `gemini malformed success body throws LlmException carrying the status`() {
        server.nextBody = "{}"
        val thrown = assertThrows(LlmException::class.java) {
            runBlocking { geminiClient().complete(listOf(LlmMessage(LlmRole.USER, "hi"))) }
        }
        assertEquals(200, thrown.status)
        assertTrue(thrown.message.orEmpty().contains("unreadable"), "message was: ${thrown.message}")
    }

    @Test
    fun `gemini redirect is not followed and surfaces as LlmException 307`() {
        val target = FakeProviderServer()
        try {
            server.nextStatus = 307
            server.nextLocation = "http://127.0.0.1:${target.port}/v1beta/models/gemini-test-model:generateContent"
            val thrown = assertThrows(LlmException::class.java) {
                runBlocking { geminiClient().complete(listOf(LlmMessage(LlmRole.USER, "hi"))) }
            }
            assertEquals(307, thrown.status)
            assertEquals(0, target.requestCount)
            assertNull(target.lastMethod)
        } finally {
            target.close()
        }
    }

    @Test
    fun `gemini concatenates every text part`() = runBlocking {
        server.nextBody =
            """{"candidates":[{"content":{"role":"model","parts":[{"text":"Hello "},""" +
                """{"inlineData":{"mimeType":"image/png","data":"xx"}},{"text":"world"}]}}]}"""
        val reply = geminiClient().complete(listOf(LlmMessage(LlmRole.USER, "hi")))
        assertEquals("Hello world", reply)
    }

    @Test
    fun `gemini model segment is url-encoded in the path`() = runBlocking {
        server.nextBody = SUCCESS_GEMINI
        val client = GeminiClient(LlmProvider.create(localBaseUrl, "gemini/test model"), API_KEY)
        client.complete(listOf(LlmMessage(LlmRole.USER, "hi")))
        assertEquals("/v1beta/models/gemini%2Ftest%20model:generateContent", server.lastPath)
    }

    @Test
    fun `gemini with only a system message sends it as the single user turn`() = runBlocking {
        server.nextBody = SUCCESS_GEMINI
        geminiClient().complete(listOf(LlmMessage(LlmRole.SYSTEM, "Be terse.")))
        val contents = JSONObject(server.lastRequestBody!!).getJSONArray("contents")
        assertEquals(1, contents.length())
        assertEquals("user", contents.getJSONObject(0).getString("role"))
        val text = contents.getJSONObject(0).getJSONArray("parts").getJSONObject(0).getString("text")
        assertTrue(text.contains("System instructions:"), "turn was: $text")
        assertTrue(text.contains("Be terse."))
    }

    @Test
    fun `gemini empty message list fails typed without a request`() {
        val thrown = assertThrows(LlmException::class.java) {
            runBlocking { geminiClient().complete(emptyList()) }
        }
        assertNull(thrown.status)
        assertTrue(thrown.message.orEmpty().contains("no messages"), "message was: ${thrown.message}")
        assertNull(server.lastMethod)
    }

    // One request at a time is all these tests make; header names are stored lowercased.
    private class FakeProviderServer : AutoCloseable {
        private val socket = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))

        val port: Int
            get() = socket.localPort

        @Volatile
        var nextStatus = 200

        @Volatile
        var nextBody = ""

        @Volatile
        var nextLocation: String? = null

        @Volatile
        var requestCount = 0

        @Volatile
        var lastMethod: String? = null

        @Volatile
        var lastPath: String? = null

        @Volatile
        var lastHeaders: Map<String, String> = emptyMap()

        @Volatile
        var lastRequestBody: String? = null

        private val worker = thread(isDaemon = true, name = "fake-provider") { serve() }

        override fun close() {
            socket.close()
        }

        private fun serve() {
            while (!socket.isClosed) {
                val connection = try {
                    socket.accept()
                } catch (e: IOException) {
                    break
                }
                try {
                    handle(connection)
                } catch (e: IOException) {
                    // A dropped client must not kill the server for the next request.
                }
            }
        }

        private fun handle(connection: Socket) {
            requestCount++
            connection.use { conn ->
                val raw = conn.getInputStream()
                val headerText = readHeaders(raw)
                val lines = headerText.split("\r\n")
                val requestLine = lines.firstOrNull().orEmpty().split(" ")
                lastMethod = requestLine.getOrNull(0)
                lastPath = requestLine.getOrNull(1)?.substringBefore("?")
                val headers = mutableMapOf<String, String>()
                lines.drop(1).forEach { line ->
                    val separator = line.indexOf(':')
                    if (separator > 0) {
                        headers[line.substring(0, separator).trim().lowercase(Locale.ROOT)] =
                            line.substring(separator + 1).trim()
                    }
                }
                lastHeaders = headers
                val contentLength = headers["content-length"]?.toIntOrNull() ?: 0
                val body = ByteArray(contentLength)
                var offset = 0
                while (offset < contentLength) {
                    val read = raw.read(body, offset, contentLength - offset)
                    if (read == -1) break
                    offset += read
                }
                lastRequestBody = body.toString(Charsets.UTF_8)
                val response = nextBody.toByteArray(Charsets.UTF_8)
                val reason = when (nextStatus) {
                    200 -> "OK"
                    307 -> "Temporary Redirect"
                    401 -> "Unauthorized"
                    404 -> "Not Found"
                    500 -> "Internal Server Error"
                    else -> "Error"
                }
                val out = conn.getOutputStream()
                out.write(
                    (
                        "HTTP/1.1 $nextStatus $reason\r\n" +
                            "Content-Type: application/json\r\n" +
                            "Content-Length: ${response.size}\r\n" +
                            "Connection: close\r\n" +
                            (nextLocation?.let { "Location: $it\r\n" } ?: "") +
                            "\r\n"
                        ).toByteArray(Charsets.UTF_8),
                )
                out.write(response)
                out.flush()
            }
        }

        private fun readHeaders(raw: InputStream): String {
            val bytes = mutableListOf<Byte>()
            while (true) {
                val next = raw.read()
                if (next == -1) break
                bytes += next.toByte()
                val size = bytes.size
                if (size >= 4 &&
                    bytes[size - 4] == '\r'.code.toByte() &&
                    bytes[size - 3] == '\n'.code.toByte() &&
                    bytes[size - 2] == '\r'.code.toByte() &&
                    bytes[size - 1] == '\n'.code.toByte()
                ) {
                    break
                }
            }
            return bytes.toByteArray().toString(Charsets.UTF_8)
        }
    }

    private companion object {
        const val API_KEY = "test-key"
        const val SUCCESS_OPENAI = """{"choices":[{"message":{"role":"assistant","content":"ok"}}]}"""
        const val SUCCESS_GEMINI = """{"candidates":[{"content":{"role":"model","parts":[{"text":"ok"}]}}]}"""
    }
}
