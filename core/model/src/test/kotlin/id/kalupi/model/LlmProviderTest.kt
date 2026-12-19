package id.kalupi.model

import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertEquals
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
            LlmProvider(baseUrl = "https://api.openai.com/v1", model = "")
        }
    }

    @Test
    fun `blank URL is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            LlmProvider(baseUrl = "", model = "gpt-4")
        }
    }

    @Test
    fun `URL without scheme is rejected`() {
        assertThrows(IllegalArgumentException::class.java) {
            LlmProvider(baseUrl = "api.openai.com/v1", model = "gpt-4")
        }
    }

    @Test
    fun `trailing slash is stripped`() {
        val provider = LlmProvider(baseUrl = "https://api.openai.com/v1/", model = "gpt-4")
        assertEquals("https://api.openai.com/v1", provider.baseUrl)
    }
}
