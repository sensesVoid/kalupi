package id.kalupi.security

import android.content.Context
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

private const val PREFS_NAME = "kalupi_secrets"
private const val IV_LENGTH = 12
private const val TAG = 128

object KeystoreKey {
    private const val ALIAS = "kalupi_secrets_key"

    fun getOrCreate(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val entry = keyStore.getEntry(ALIAS, null)
        return if (entry is KeyStore.SecretKeyEntry) entry.secretKey
        else {
            val keyGenerator = KeyGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_AES,
                "AndroidKeyStore"
            )
            keyGenerator.init(
                KeyGenParameterSpec.Builder(
                    ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build()
            )
            keyGenerator.generateKey()
        }
    }
}

class SecretStore(
    context: Context,
    keyProvider: () -> SecretKey = { KeystoreKey.getOrCreate() }
) {
    private val _keyProvider: () -> SecretKey = keyProvider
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

    // A corrupt stored value or an unavailable Keystore key reads as "no secret" instead of crashing.
    fun get(name: String): String? {
        return try {
            val base64 = sharedPrefs.getString(name, null) ?: return null
            val combined = android.util.Base64.decode(base64, android.util.Base64.NO_WRAP)
            if (combined.size < IV_LENGTH) return null
            val iv = combined.copyOfRange(0, IV_LENGTH)
            val ciphertext = combined.copyOfRange(IV_LENGTH, combined.size)
            val key = _keyProvider()
            decrypt(ciphertext, key, iv)
        } catch (e: Exception) {
            null
        }
    }

    fun remove(name: String) {
        sharedPrefs.edit().remove(name).apply()
    }

    /**
     * Generates a random 12-byte IV using SecureRandom.
     */
    private fun generateIV(): ByteArray {
        val iv = ByteArray(IV_LENGTH)
        java.security.SecureRandom().nextBytes(iv)
        return iv
    }

    private fun encrypt(plaintext: String, key: SecretKey, iv: ByteArray): ByteArray {
        val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(javax.crypto.Cipher.ENCRYPT_MODE, key, javax.crypto.spec.GCMParameterSpec(TAG, iv))
        return cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
    }

    /**
     * Decrypts ciphertext using AES/GCM/NoPadding.
     * <p>
     * Returns null if the ciphertext is tampered or otherwise undecryptable —
     * there is nothing safe to return in that case.
     */
    private fun decrypt(ciphertext: ByteArray, key: SecretKey, iv: ByteArray): String? {
        try {
            val cipher = javax.crypto.Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(javax.crypto.Cipher.DECRYPT_MODE, key, javax.crypto.spec.GCMParameterSpec(TAG, iv))
            return String(cipher.doFinal(ciphertext), Charsets.UTF_8)
        } catch (e: Exception) {
            return null
        }
    }
}