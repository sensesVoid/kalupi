package id.kalupi.security

import org.junit.Before
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.RuntimeEnvironment

import javax.crypto.spec.SecretKeySpec

// R5: SecretStore tests run on the JVM under Robolectric.
// The runner is JUnit 5 (Jupiter) bridged to Robolectric by the vintage engine.
@org.junit.runner.RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SecretStoreTest {

    private lateinit var store: SecretStore
    private val testContext = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        // Inject a fixed key for Robolectric (Keystore not available)
        store = SecretStore(testContext) { SecretKeySpec(ByteArray(16) { it.toByte() }, "AES") }
    }

    @Test
    fun `value round-trips put then get`() {
        store.put("test-key", "hello-secret")
        val result = store.get("test-key")
        assertEquals("hello-secret", result)
    }

    @Test
    fun `raw SharedPreferences value does not contain plaintext`() {
        store.put("private-key", "super-secret-text")
        val pref = testContext.getSharedPreferences("kalupi_secrets", android.content.Context.MODE_PRIVATE)
        val stored = pref.getString("private-key", "")

        // The stored value must not be the plaintext
        assert(stored != "super-secret-text") { "Stored value must not be plaintext" }

        // The stored value must not be the Base64 of the plaintext
        val expectedB64 = android.util.Base64.encodeToString("super-secret-text".toByteArray(), android.util.Base64.NO_WRAP)
        assert(stored != expectedB64) { "Stored value must not be plaintext Base64" }
    }

    @Test
    fun `overwrite replaces the value`() {
        store.put("overwrite-key", "first")
        store.put("overwrite-key", "second")
        val result = store.get("overwrite-key")
        assertEquals("second", result)
    }

    @Test
    fun `remove makes get return null`() {
        store.put("to-remove", "value")
        store.remove("to-remove")
        val result = store.get("to-remove")
        assertNull(result)
    }

    @Test
    fun `two instances over the same context read each other value`() {
        val store1 = SecretStore(testContext) { SecretKeySpec(ByteArray(16) { it.toByte() }, "AES") }
        val store2 = SecretStore(testContext) { SecretKeySpec(ByteArray(16) { it.toByte() }, "AES") }

        store1.put("shared-key", "from-store1")
        val result = store2.get("shared-key")
        assertEquals("from-store1", result)
    }

    @Test
    fun `get of a missing name is null`() {
        val result = store.get("non-existent")
        assertNull(result)
    }

    @Test
    fun `tampered ciphertext returns null`() {
        store.put("tampered-key", "original-value")
        // Tamper with the stored Base64 by flipping a character
        val prefs = testContext.getSharedPreferences("kalupi_secrets", android.content.Context.MODE_PRIVATE)
        val original = prefs.getString("tampered-key", "")
        val tampered = if (original != null) {
            original.take(original.length - 1) + (if (original.last().isUpperCase()) {
                original.last().toLowerCase()
            } else {
                original.last().toUpperCase()
            })
        } else {
            original
        }
        prefs.edit().putString("tampered-key", tampered).commit()

        val result = store.get("tampered-key")
        assertNull(result) { "Tampered ciphertext should return null" }
    }
}