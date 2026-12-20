package id.kalupi.data.backup

import org.junit.Test
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue

class BackupCodecTest {

    private val passphrase = "correct horse".toCharArray()
    private val payload = "a payload that is not a block multiple".toByteArray()

    // Fixed salt and IV make the archive deterministic, so a test can tamper one field.
    private val salt = ByteArray(16) { it.toByte() }
    private val iv = ByteArray(12) { (it + 1).toByte() }

    private fun archive(): ByteArray = BackupCodec.encrypt(payload, passphrase, salt = salt, iv = iv)

    @Test
    fun `a payload round-trips`() {
        val decrypted = BackupCodec.decrypt(BackupCodec.encrypt(payload, passphrase), passphrase)

        assertArrayEquals(payload, decrypted)
    }

    @Test
    fun `the empty payload round-trips`() {
        val decrypted = BackupCodec.decrypt(BackupCodec.encrypt(ByteArray(0), passphrase), passphrase)

        assertArrayEquals(ByteArray(0), decrypted)
    }

    @Test
    fun `a wrong passphrase fails without leaking it`() {
        val encrypted = BackupCodec.encrypt(payload, passphrase)

        val error = assertThrows(BackupException::class.java) {
            BackupCodec.decrypt(encrypted, "wrong horse".toCharArray())
        }

        assertTrue(error.message!!.contains("passphrase"))
        assertFalse(error.message!!.contains("wrong horse"))
    }

    @Test
    fun `one flipped ciphertext byte fails`() {
        val tampered = archive()
        tampered[tampered.size - 1] = (tampered[tampered.size - 1].toInt() xor 1).toByte()

        assertThrows(BackupException::class.java) { BackupCodec.decrypt(tampered, passphrase) }
    }

    @Test
    fun `a wrong checksum is rejected after decryption`() {
        val tampered = archive()
        // magic (7) + version (4) + salt (16) + iv (12) = 39: the first checksum byte.
        tampered[39] = (tampered[39].toInt() xor 1).toByte()

        val error = assertThrows(BackupException::class.java) {
            BackupCodec.decrypt(tampered, passphrase)
        }

        assertTrue(error.message!!.contains("checksum"))
    }

    @Test
    fun `a truncated archive fails with a readable message`() {
        val error = assertThrows(BackupException::class.java) {
            BackupCodec.decrypt(byteArrayOf(1, 2, 3), passphrase)
        }

        assertNotNull(error.message)
        assertTrue(error.message!!.contains("truncated"))
    }

    @Test
    fun `an archive cut inside the ciphertext fails`() {
        val full = archive()

        assertThrows(BackupException::class.java) {
            BackupCodec.decrypt(full.copyOfRange(0, full.size - 5), passphrase)
        }
    }

    @Test
    fun `a foreign file is not mistaken for a backup`() {
        val foreign = ByteArray(100) { it.toByte() }

        val error = assertThrows(BackupException::class.java) {
            BackupCodec.decrypt(foreign, passphrase)
        }

        assertTrue(error.message!!.contains("not a Kalupi backup"))
    }

    @Test
    fun `two encryptions of the same payload differ`() {
        val first = BackupCodec.encrypt(payload, passphrase)
        val second = BackupCodec.encrypt(payload, passphrase)

        assertFalse(first.contentEquals(second))
    }

    @Test
    fun `the caller's passphrase is left for the caller to zero`() {
        val callerOwned = "leave me".toCharArray()

        BackupCodec.decrypt(BackupCodec.encrypt(payload, callerOwned), callerOwned)

        assertArrayEquals("leave me".toCharArray(), callerOwned)
    }
}
