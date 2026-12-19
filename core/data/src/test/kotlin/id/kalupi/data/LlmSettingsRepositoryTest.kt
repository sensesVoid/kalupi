package id.kalupi.data

import android.content.Context
import android.content.SharedPreferences
import id.kalupi.model.LlmProvider
import id.kalupi.security.SecretStore
import javax.crypto.KeyGenerator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// Robolectric cannot drive the Android Keystore, so the real SecretStore gets a fixed key.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LlmSettingsRepositoryTest {

    private lateinit var repository: LlmSettingsRepository
    private lateinit var secretStore: SecretStore
    private lateinit var sharedPrefs: SharedPreferences

    @Before
    fun setUp() {
        val context = RuntimeEnvironment.getApplication()
        val key = KeyGenerator.getInstance("AES").apply { init(128) }.generateKey()
        secretStore = SecretStore(context) { key }
        sharedPrefs = context.getSharedPreferences("kalupi_llm", Context.MODE_PRIVATE)
        sharedPrefs.edit().clear().commit()
        secretStore.remove("llm_api_key")
        repository = LlmSettingsRepository(secretStore, sharedPrefs)
    }

    @Test
    fun `observe is null before the first save`() = runBlocking {
        assertNull(repository.observe().first())
    }

    @Test
    fun `save then observe returns the provider with hasKey true`() = runBlocking {
        repository.save(LlmProvider.create("https://api.openai.com/v1", "gpt-4"), "test-key")

        val settings = repository.observe().first()
        assertTrue(settings!!.hasKey)
        assertEquals("https://api.openai.com/v1", settings.provider.baseUrl)
        assertEquals("gpt-4", settings.provider.model)
    }

    @Test
    fun `the key is in SecretStore but never in the settings or the prefs`() = runBlocking {
        repository.save(LlmProvider.create("https://api.openai.com/v1", "gpt-4"), "test-key")

        assertEquals("test-key", secretStore.get("llm_api_key"))

        val settings = repository.observe().first()!!
        assertFalse(settings.provider.baseUrl.contains("test-key"))
        assertFalse(settings.provider.model.contains("test-key"))
        assertTrue(sharedPrefs.all.values.none { it.toString().contains("test-key") })
    }

    @Test
    fun `clear removes the provider and the key and observe is null again`() = runBlocking {
        repository.save(LlmProvider.create("https://api.openai.com/v1", "gpt-4"), "test-key")
        repository.clear()

        assertNull(repository.observe().first())
        assertNull(secretStore.get("llm_api_key"))
        assertNull(sharedPrefs.getString("base_url", null))
        assertNull(sharedPrefs.getString("model", null))
    }

    @Test
    fun `a new repository over the same stores reads back the saved provider`() = runBlocking {
        repository.save(LlmProvider.create("https://openrouter.ai/api/v1", "some-model"), "test-key")

        val reloaded = LlmSettingsRepository(secretStore, sharedPrefs).observe().first()!!
        assertEquals("https://openrouter.ai/api/v1", reloaded.provider.baseUrl)
        assertEquals("some-model", reloaded.provider.model)
        assertTrue(reloaded.hasKey)
    }

    @Test
    fun `a blank API key is rejected and nothing is saved`() {
        assertThrows(IllegalArgumentException::class.java) {
            runBlocking {
                repository.save(LlmProvider.create("https://api.openai.com/v1", "gpt-4"), "")
            }
        }
        runBlocking { assertNull(repository.observe().first()) }
        assertNull(secretStore.get("llm_api_key"))
    }

    @Test
    fun `saving a second time overwrites the provider and the key`() = runBlocking {
        repository.save(LlmProvider.create("https://api.openai.com/v1", "gpt-4"), "key-one")
        repository.save(LlmProvider.create("https://openrouter.ai/api/v1", "some-model"), "key-two")

        val settings = repository.observe().first()!!
        assertEquals("https://openrouter.ai/api/v1", settings.provider.baseUrl)
        assertEquals("some-model", settings.provider.model)
        assertTrue(settings.hasKey)
        assertEquals("key-two", secretStore.get("llm_api_key"))
        assertEquals("https://openrouter.ai/api/v1", sharedPrefs.getString("base_url", null))
    }
}
