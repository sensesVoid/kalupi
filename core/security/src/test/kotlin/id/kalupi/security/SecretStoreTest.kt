package id.kalupi.security

import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.RuntimeEnvironment
import org.junit.Assert
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import java.security.SecureRandom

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
        // Use deterministic seed so all test instances share the same key
        val keyGen = KeyGenerator.getInstance("AES")
        keyGen.init(128)
        val key: SecretKey = keyGen.generateKey()
        store = SecretStore(testContext) { key }
    }

    @Test
    fun `value round-trips put then get`() {
        store.put("test-key", "hello-secret")
        val result = store.get("test-key")
        Assert.assertEquals("hello-secret", result)
    }

    @Test
    fun `raw SharedPreferences value does not contain plaintext`() {
        store.put("private-key", "super-secret-text")
        val prefs = testContext.getSharedPreferences("kalupi_secrets", android.content.Context.MODE_PRIVATE)
        val stored = prefs.getString("private-key", "")

        // The stored value must not be the plaintext
        Assert.assertNotEquals("super-secret-text", stored)
        // The stored value must not be the Base64 of the plaintext
        val expectedB64 = android.util.Base64.encodeToString("super-secret-text".toByteArray(), android.util.Base64.NO_WRAP)
        Assert.assertNotEquals(expectedB64, stored)
    }

    @Test
    fun `overwrite replaces the value`() {
        store.put("overwrite-key", "first")
        store.put("overwrite-key", "second")
        val result = store.get("overwrite-key")
        Assert.assertEquals("second", result)
    }

    @Test
    fun `remove makes get return null`() {
        store.put("to-remove", "value")
        store.remove("to-remove")
        val result = store.get("to-remove")
        Assert.assertNull(result)
    }

    @Test
    fun `two instances over the same context read each other value`() {
        val keyGen = KeyGenerator.getInstance("AES")
        keyGen.init(128)
        val key = keyGen.generateKey()
        // Both stores share the same key instance
        val store1 = SecretStore(testContext) { key }
        val store2 = SecretStore(testContext) { key }

        store1.put("shared-key", "from-store1")
        val result = store2.get("shared-key")
        Assert.assertEquals("from-store1", result)
    }

    @Test
    fun `get of a missing name is null`() {
        val result = store.get("non-existent")
        Assert.assertNull(result)
    }

    @Test
    fun `tampered ciphertext returns null`() {
        store.put("tampered-key", "original-value")
        // Tamper with the stored Base64 by removing last char
        val prefs = testContext.getSharedPreferences("kalupi_secrets", android.content.Context.MODE_PRIVATE)
        val original = prefs.getString("tampered-key", "")
        val tampered = if (original != null) {
            original.take(original.length - 1)
        } else {
            original
        }
        prefs.edit().putString("tampered-key", tampered).commit()

        val result = store.get("tampered-key")
        Assert.assertNull(result)
    }

    @Test
    fun `a corrupt stored value reads as null instead of throwing`() {
        val prefs = testContext.getSharedPreferences("kalupi_secrets", android.content.Context.MODE_PRIVATE)
        prefs.edit().putString("corrupt-key", "not-valid-base64!!!").commit()
        Assert.assertNull(store.get("corrupt-key"))
    }
}