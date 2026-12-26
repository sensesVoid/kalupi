package id.kalupi.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

class LlmProviderTest {

    @Test
    fun `valid provider round-trips`() {
        val provider = LlmProvider.create("https://api.openai.com/v1", "gpt-4")
        assertEquals("https://api.openai.com/v1", provider.baseUrl)
        assertEquals("gpt-4", provider.model)
    }

    @Test
    fun `blank model is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            LlmProvider.create("https://api.openai.com/v1", "")
        }
    }

    @Test
    fun `blank URL is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            LlmProvider.create("", "gpt-4")
        }
    }

    @Test
    fun `URL without scheme is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            LlmProvider.create("api.openai.com/v1", "gpt-4")
        }
    }

    @Test
    fun `hostless URL is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            LlmProvider.create("https://", "gpt-4")
        }
        assertThrows(IllegalArgumentException::class.java) {
            LlmProvider.create("https:///v1", "gpt-4")
        }
    }

    @Test
    fun `trailing slash is stripped`() {
        val provider = LlmProvider.create("https://api.openai.com/v1/", "gpt-4")
        assertEquals("https://api.openai.com/v1", provider.baseUrl)
    }

    @Test
    fun `multiple trailing slashes are stripped`() {
        val provider = LlmProvider.create("https://api.openai.com/v1///", "gpt-4")
        assertEquals("https://api.openai.com/v1", provider.baseUrl)
    }

    @Test
    fun `http preset URL is accepted`() {
        val provider = LlmProvider.create("http://localhost:11434/v1", "llama3")
        assertEquals("http://localhost:11434/v1", provider.baseUrl)
        assertEquals("llama3", provider.model)
    }

    @Test
    fun `cleartext http to a remote host is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            LlmProvider.create("http://api.openai.com/v1", "gpt-4")
        }
    }

    @Test
    fun `cleartext http to loopback addresses is accepted`() {
        assertEquals(
            "http://127.0.0.1:11434/v1",
            LlmProvider.create("http://127.0.0.1:11434/v1", "llama3").baseUrl,
        )
        assertEquals(
            "http://127.4.5.6:11434/v1",
            LlmProvider.create("http://127.4.5.6:11434/v1", "llama3").baseUrl,
        )
    }

    @Test
    fun `cleartext http to a lookalike host is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            LlmProvider.create("http://127.0.0.1.example.com/v1", "gpt-4")
        }
    }
}
