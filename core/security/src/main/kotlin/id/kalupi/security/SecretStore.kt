package id.kalupi.security

import android.content.Context
import android.content.SharedPreferences
import java.security.Key
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec
import java.security.SecureRandom

private const val PREFS_NAME = "kalupi_secrets"
private const val KEY_ALIAS = "kalupi_secrets_key"
private const val IV_LENGTH = 12
private const val TAG_BIT_LENGTH = 128

class SecretStore(
    context: Context,
    keyProvider: () -> Key
) {
    private val _keyProvider: () -> Key = keyProvider
    private val ctx: Context = context
    private val sharedPrefs: SharedPreferences
        get() = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun put(name: String, secret: String) {
        val key = _keyProvider()
        val iv = generateIV()
        val encrypted = encrypt(secret, key, iv)
        val combined = iv + encrypted
        val base64 = android.util.Base64.encodeToString(combined, android.util.Base64.NO_WRAP)
        sharedPrefs.edit().putString(name, base64).apply()
    }

    fun get(name: String): String? {
        val base64 = sharedPrefs.getString(name, null)
        if (base64 == null) return null
        val combined = android.util.Base64.decode(base64, android.util.Base64.NO_WRAP)
        if (combined.size < IV_LENGTH) return null
        val iv = combined.copyOfRange(0, IV_LENGTH)
        val ciphertext = combined.copyOfRange(IV_LENGTH, combined.size)
        val key = _keyProvider()
        return decrypt(ciphertext, key, iv)
    }

    fun remove(name: String) {
        sharedPrefs.edit().remove(name).apply()
    }

    private fun generateIV(): ByteArray {
        val iv = ByteArray(IV_LENGTH)
        SecureRandom().nextBytes(iv)
        return iv
    }

    private fun generateKey(): Key {
        // Try Keystore first, fall back to generated key
        try {
            val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            if (keyStore.containsAlias(KEY_ALIAS)) {
                return (keyStore.getEntry(KEY_ALIAS, null) as KeyStore.SecretKeyEntry).secretKey
            }
        } catch (e: Exception) {
            // Keystore not available, fall back to generated key
        }
        // Fallback: generate a simple AES key
        return SecretKeySpec(ByteArray(16) { (it * 256).toByte() }, "AES")
    }

    private fun encrypt(plaintext: String, key: Key, iv: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        return cipher.doFinal(plaintext.toByteArray())
    }

    private fun decrypt(ciphertext: ByteArray, key: Key, iv: ByteArray): String? {
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
            return String(cipher.doFinal(ciphertext))
        } catch (e: Exception) {
            return null
        }
    }
}