package id.kalupi.security

import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.RuntimeEnvironment
import org.junit.jupiter.api.Assertions
import kotlin.test.assertTrue

// R5: SecretStore tests run on the JVM under Robolectric.
// Robolectric cannot drive the Android Keystore, so inject a fixed key in tests.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SecretStoreTest {

    private lateinit var store: SecretStore
    private val testContext = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        // Inject a fixed key for Robolectric (Keystore not available)
        val key = javax.crypto.SecretKeySpec(ByteArray(16) { it.toByte() }, "AES")
        store = SecretStore(testContext) { key }
    }

    @Test
    fun `value round-trips put then get`() {
        store.put("test-key", "hello-secret")
        val result = store.get("test-key")
        Assertions.assertEquals("hello-secret", result)
    }

    @Test
    fun `raw SharedPreferences value does not contain plaintext`() {
        store.put("private-key", "super-secret-text")
        val prefs = testContext.getSharedPreferences("kalupi_secrets", android.content.Context.MODE_PRIVATE)
        val stored = prefs.getString("private-key", "")

        // The stored value must not be the plaintext
        Assertions.assertNotEquals("super-secret-text", stored)
        // The stored value must not be the Base64 of the plaintext
        val expectedB64 = android.util.Base64.encodeToString("super-secret-text".toByteArray(), android.util.Base64.NO_WRAP)
        Assertions.assertNotEquals(expectedB64, stored)
    }

    @Test
    fun `overwrite replaces the value`() {
        store.put("overwrite-key", "first")
        store.put("overwrite-key", "second")
        val result = store.get("overwrite-key")
        Assertions.assertEquals("second", result)
    }

    @Test
    fun `remove makes get return null`() {
        store.put("to-remove", "value")
        store.remove("to-remove")
        val result = store.get("to-remove")
        Assertions.assertNull(result)
    }

    @Test
    fun `two instances over the same context read each other value`() {
        val store1 = SecretStore(testContext) { javax.crypto.SecretKeySpec(ByteArray(16) { it.toByte() }, "AES") }
        val store2 = SecretStore(testContext) { javax.crypto.SecretKeySpec(ByteArray(16) { it.toByte() }, "AES") }

        store1.put("shared-key", "from-store1")
        val result = store2.get("shared-key")
        Assertions.assertEquals("from-store1", result)
    }

    @Test
    fun `get of a missing name is null`() {
        val result = store.get("non-existent")
        Assertions.assertNull(result)
    }

    @Test
    fun `tampered ciphertext returns null`() {
        store.put("tampered-key", "original-value")
        // Tamper with the stored Base64 by flipping a char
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
        Assertions.assertNull(result)
    }
}