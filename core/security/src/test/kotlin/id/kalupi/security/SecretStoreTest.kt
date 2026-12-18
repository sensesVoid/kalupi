package id.kalupi.security

import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.RuntimeEnvironment

// R5: SecretStore tests run on the JVM under Robolectric.
// Robolectric cannot drive the Android Keystore, so inject a fixed key in tests.
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SecretStoreTest {

    private lateinit var store: SecretStore
    private val testContext = RuntimeEnvironment.getApplication()

    @Before
    fun setUp() {
        // Inject a fixed test key for Robolectric (Keystore not available)
        // Per task specification: SecretStore(context) { SecretKeySpec(ByteArray(16) { it.toByte() }, "AES") }
        val key = javax.crypto.spec.SecretKeySpec(ByteArray(16) { (it * 17).toByte() }, "AES")
        store = SecretStore(testContext) { key }
    }

    @Test
    fun `value round-trips put then get`() {
        store.put("test-key", "hello-secret")
        val result = store.get("test-key")
        if (result != "hello-secret") throw AssertionError("value should round-trip correctly")
    }

    @Test
    fun `raw SharedPreferences value does not contain plaintext`() {
        store.put("private-key", "super-secret-text")
        val prefs = testContext.getSharedPreferences("kalupi_secrets", android.content.Context.MODE_PRIVATE)
        val stored = prefs.getString("private-key", "")

        // The stored value must not be the plaintext
        if (stored == "super-secret-text") throw AssertionError("Stored value must not be plaintext")
        // The stored value must not be the Base64 of the plaintext
        val expectedB64 = android.util.Base64.encodeToString("super-secret-text".toByteArray(), android.util.Base64.NO_WRAP)
        if (stored == expectedB64) throw AssertionError("Stored value must not be plaintext Base64")
    }

    @Test
    fun `overwrite replaces the value`() {
        store.put("overwrite-key", "first")
        store.put("overwrite-key", "second")
        val result = store.get("overwrite-key")
        if (result != "second") throw AssertionError("overwrite should replace the value")
    }

    @Test
    fun `remove makes get return null`() {
        store.put("to-remove", "value")
        store.remove("to-remove")
        val result = store.get("to-remove")
        if (result != null) throw AssertionError("get after remove should return null")
    }

    @Test
    fun `two instances over the same context read each other value`() {
        val store1 = SecretStore(testContext) { javax.crypto.spec.SecretKeySpec(ByteArray(16) { (it * 17).toByte() }, "AES") }
        val store2 = SecretStore(testContext) { javax.crypto.spec.SecretKeySpec(ByteArray(16) { (it * 17).toByte() }, "AES") }

        store1.put("shared-key", "from-store1")
        val result = store2.get("shared-key")
        if (result != "from-store1") throw AssertionError("second instance should read first's value")
    }

    @Test
    fun `get of a missing name is null`() {
        val result = store.get("non-existent")
        if (result != null) throw AssertionError("get of missing name should return null")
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
        if (result != null) throw AssertionError("tampered ciphertext should return null")
    }
}