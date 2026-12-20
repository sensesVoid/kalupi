package id.kalupi.data.backup

import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * A backup archive failure with a message safe to show the user: it never contains the
 * passphrase or any decrypted content.
 */
class BackupException internal constructor(message: String, cause: Throwable? = null) :
    Exception(message, cause)

/**
 * The encrypted backup archive (Spec §14).
 *
 * Layout, big-endian:
 *   [7]  magic "KALUPI1"
 *   [4]  format version
 *   [16] PBKDF2 salt
 *   [12] AES-GCM IV
 *   [32] SHA-256 of the plaintext payload
 *   [..] ciphertext with the 128-bit GCM tag appended
 *
 * The key is PBKDF2-HMAC-SHA256, 210,000 iterations, 256 bits. The passphrase array is
 * owned by the caller: this codec never zeroes it, and the caller zeroes it after use.
 */
object BackupCodec {

    private const val MAGIC = "KALUPI1"
    private const val FORMAT_VERSION = 1

    private const val SALT_LENGTH = 16
    private const val IV_LENGTH = 12
    private const val CHECKSUM_LENGTH = 32
    private const val GCM_TAG_BITS = 128

    private const val KDF_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val KDF_ITERATIONS = 210_000
    private const val KEY_BITS = 256

    private const val HEADER_LENGTH = 7 + 4 + SALT_LENGTH + IV_LENGTH + CHECKSUM_LENGTH

    /** Encrypts [payload] into an archive. Random salt and IV by default; fixed ones for tests. */
    fun encrypt(
        payload: ByteArray,
        passphrase: CharArray,
        salt: ByteArray = randomBytes(SALT_LENGTH),
        iv: ByteArray = randomBytes(IV_LENGTH),
    ): ByteArray {
        require(salt.size == SALT_LENGTH) { "salt must be $SALT_LENGTH bytes" }
        require(iv.size == IV_LENGTH) { "iv must be $IV_LENGTH bytes" }
        val key = deriveKey(passphrase, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        val ciphertext = cipher.doFinal(payload)
        return ByteBuffer.allocate(HEADER_LENGTH + ciphertext.size)
            .put(MAGIC.toByteArray(Charsets.US_ASCII))
            .putInt(FORMAT_VERSION)
            .put(salt)
            .put(iv)
            .put(sha256(payload))
            .put(ciphertext)
            .array()
    }

    /**
     * Decrypts an archive made by [encrypt].
     *
     * @throws BackupException when the archive is not a Kalupi archive, was made by another
     *         format version, is truncated, is damaged, or the passphrase is wrong
     */
    fun decrypt(archive: ByteArray, passphrase: CharArray): ByteArray {
        if (archive.size <= HEADER_LENGTH) {
            throw BackupException("The backup file is truncated or not a Kalupi backup.")
        }
        val buffer = ByteBuffer.wrap(archive)
        val magic = ByteArray(MAGIC.length).also(buffer::get)
        if (String(magic, Charsets.US_ASCII) != MAGIC) {
            throw BackupException("This is not a Kalupi backup file.")
        }
        val version = buffer.int
        if (version != FORMAT_VERSION) {
            throw BackupException("This backup was made by a different version of Kalupi.")
        }
        val salt = ByteArray(SALT_LENGTH).also(buffer::get)
        val iv = ByteArray(IV_LENGTH).also(buffer::get)
        val checksum = ByteArray(CHECKSUM_LENGTH).also(buffer::get)
        val ciphertext = ByteArray(buffer.remaining()).also(buffer::get)

        val key = deriveKey(passphrase, salt)
        val plaintext = try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.doFinal(ciphertext)
        } catch (e: GeneralSecurityException) {
            // A wrong passphrase and a tampered archive both fail the GCM tag check.
            throw BackupException("The passphrase is wrong or the backup file is damaged.", e)
        }
        if (!MessageDigest.isEqual(checksum, sha256(plaintext))) {
            throw BackupException("The backup file is damaged (checksum mismatch).")
        }
        return plaintext
    }

    private fun deriveKey(passphrase: CharArray, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(passphrase, salt, KDF_ITERATIONS, KEY_BITS)
        return try {
            val keyBytes = SecretKeyFactory.getInstance(KDF_ALGORITHM).generateSecret(spec).encoded
            try {
                SecretKeySpec(keyBytes, "AES")
            } finally {
                keyBytes.fill(0)
            }
        } finally {
            // Clears PBEKeySpec's internal copy only, never the caller's array.
            spec.clearPassword()
        }
    }

    private fun sha256(bytes: ByteArray): ByteArray =
        MessageDigest.getInstance("SHA-256").digest(bytes)

    private fun randomBytes(size: Int): ByteArray =
        ByteArray(size).also { SecureRandom().nextBytes(it) }
}
