package id.kalupi.settings

import android.content.ContentResolver
import android.net.Uri
import androidx.room.Room
import id.kalupi.data.backup.BackupCodec
import id.kalupi.data.backup.BackupRepository
import id.kalupi.database.KalupiDatabase
import id.kalupi.database.entity.AccountEntity
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertArrayEquals
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

// Robolectric ships a JUnit 4 runner; assertions are Jupiter per controller rule 3. SAF is
// faked through ShadowContentResolver's per-URI streams (ContentResolver's open*Stream are
// final, so they cannot be overridden).
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BackupViewModelTest {

    private val clock = Clock.fixed(Instant.parse("2026-12-20T08:00:00Z"), ZoneOffset.UTC)

    private lateinit var db: KalupiDatabase
    private lateinit var backupRepository: BackupRepository
    private lateinit var contentResolver: ContentResolver
    private lateinit var shadowResolver: ShadowContentResolver
    private val scopes = mutableListOf<CoroutineScope>()

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), KalupiDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        backupRepository = BackupRepository(db, clock)
        contentResolver = RuntimeEnvironment.getApplication().contentResolver
        shadowResolver = shadowOf(contentResolver)
    }

    @After
    fun tearDown() {
        scopes.forEach { it.cancel() }
        db.close()
    }

    private fun viewModel(): BackupViewModel {
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }
        return BackupViewModel(
            backupRepository = backupRepository,
            contentResolver = contentResolver,
            clock = clock,
            scope = scope,
        )
    }

    private suspend fun seedAccount(id: String, name: String) {
        db.accountDao().insert(AccountEntity(id, name, "BANK", 100_000, null, archived = false))
    }

    private suspend fun accountIds(): List<String> = db.accountDao().all().map { it.id }

    @Test
    fun `export with a mismatched confirmation is rejected before touching SAF`() = runBlocking {
        seedAccount("bank", "Bank")
        val uri = Uri.parse("content://test/backup-mismatch.kalupi")
        var outputTouched = false
        val out = ByteArrayOutputStream()
        shadowResolver.registerOutputStreamSupplier(uri) {
            outputTouched = true
            out
        }
        val viewModel = viewModel()

        val passphrase = "correct horse".toCharArray()
        val confirm = "different".toCharArray()
        viewModel.export(passphrase, confirm, uri)

        val state = viewModel.state.value
        assertTrue(state is BackupState.Error, "expected Error but was $state")
        assertFalse(outputTouched, "SAF output stream must not be opened on a mismatch")
        assertEquals(0, out.size())
        assertTrue(passphrase.all { it.code == 0 }, "passphrase array must be zeroed")
        assertTrue(confirm.all { it.code == 0 }, "confirmation array must be zeroed")
    }

    @Test
    fun `export with an empty passphrase is rejected before touching SAF`() = runBlocking {
        val uri = Uri.parse("content://test/backup-empty.kalupi")
        var outputTouched = false
        shadowResolver.registerOutputStreamSupplier(uri) {
            outputTouched = true
            ByteArrayOutputStream()
        }
        val viewModel = viewModel()

        viewModel.export(charArrayOf(), charArrayOf(), uri)

        assertTrue(viewModel.state.value is BackupState.Error)
        assertFalse(outputTouched, "SAF output stream must not be opened for an empty passphrase")
    }

    @Test
    fun `successful export reports the uri and the file decrypts back to the payload`() = runBlocking {
        seedAccount("bank", "Bank")
        val uri = Uri.parse("content://test/backup-ok.kalupi")
        val out = ByteArrayOutputStream()
        shadowResolver.registerOutputStream(uri, out)
        val viewModel = viewModel()

        val passphrase = "correct horse".toCharArray()
        val confirm = "correct horse".toCharArray()
        viewModel.export(passphrase, confirm, uri)

        val exported = withTimeout(15_000) {
            viewModel.state.first { it is BackupState.Exported }
        } as BackupState.Exported
        assertEquals(uri, exported.uri)
        assertTrue(passphrase.all { it.code == 0 }, "passphrase array must be zeroed after use")
        assertTrue(confirm.all { it.code == 0 }, "confirmation array must be zeroed after use")

        val expectedPayload = backupRepository.export()
        val decrypted = BackupCodec.decrypt(out.toByteArray(), "correct horse".toCharArray())
        assertArrayEquals(expectedPayload, decrypted)
    }

    @Test
    fun `restore with a wrong passphrase surfaces an error and leaves the data untouched`() = runBlocking {
        seedAccount("bank", "Bank")
        val archive = BackupCodec.encrypt(backupRepository.export(), "right passphrase".toCharArray())
        val uri = Uri.parse("content://test/backup-wrong-pass.kalupi")
        shadowResolver.registerInputStream(uri, ByteArrayInputStream(archive))
        val viewModel = viewModel()

        viewModel.restore("wrong passphrase".toCharArray(), uri)

        val error = withTimeout(15_000) {
            viewModel.state.first { it is BackupState.Error }
        } as BackupState.Error
        assertFalse(error.message.contains("wrong passphrase"), "error must not contain the passphrase")
        assertFalse(error.message.contains("right passphrase"), "error must not contain the passphrase")
        assertEquals(listOf("bank"), accountIds())
    }

    @Test
    fun `restore of an oversized file fails cleanly and leaves the data untouched`() = runBlocking {
        seedAccount("bank", "Bank")
        val uri = Uri.parse("content://test/backup-huge.kalupi")
        val chunk = ByteArray(64 * 1024)
        val endless = object : java.io.InputStream() {
            override fun read(): Int = 0

            override fun read(b: ByteArray, off: Int, len: Int): Int {
                val n = minOf(len, chunk.size)
                System.arraycopy(chunk, 0, b, off, n)
                return n
            }
        }
        shadowResolver.registerInputStream(uri, endless)
        val viewModel = viewModel()

        viewModel.restore("the passphrase".toCharArray(), uri)

        val error = withTimeout(15_000) {
            viewModel.state.first { it is BackupState.Error }
        } as BackupState.Error
        assertTrue(error.message.contains("too large"), "message was ${error.message}")
        assertEquals(listOf("bank"), accountIds())
    }

    @Test
    fun `restore replaces the data only when restore is called explicitly`() = runBlocking {
        // A backup holding only "other", then the device goes back to holding only "bank".
        seedAccount("other", "Other")
        val archive = BackupCodec.encrypt(backupRepository.export(), "the passphrase".toCharArray())
        db.accountDao().deleteAll()
        seedAccount("bank", "Bank")

        val uri = Uri.parse("content://test/backup-replace.kalupi")
        shadowResolver.registerInputStream(uri, ByteArrayInputStream(archive))
        val viewModel = viewModel()

        // No explicit restore call (the screen's confirmation dialog has not been confirmed):
        // nothing is restored and the current data stands.
        assertEquals(BackupState.Idle, viewModel.state.value)
        assertEquals(listOf("bank"), accountIds())

        viewModel.restore("the passphrase".toCharArray(), uri)

        withTimeout(15_000) { viewModel.state.first { it is BackupState.Restored } }
        assertEquals(listOf("other"), accountIds())
    }
}
