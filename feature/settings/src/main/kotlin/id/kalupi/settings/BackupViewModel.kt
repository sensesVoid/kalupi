package id.kalupi.settings

import android.content.ContentResolver
import android.net.Uri
import id.kalupi.data.backup.BackupCodec
import java.io.ByteArrayOutputStream
import id.kalupi.data.backup.BackupException
import id.kalupi.data.backup.BackupRepository
import java.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed class BackupState {
    object Idle : BackupState()
    object Working : BackupState()
    data class Exported(val uri: Uri) : BackupState()
    object Restored : BackupState()
    data class Error(val message: String) : BackupState()
}

/**
 * Backup and restore (Spec §14). The passphrase arrays are owned by the caller screen: this
 * class zeroes them as soon as they have been used (including on validation failure) and never
 * stores, logs or exposes them. The clock stamps nothing here — [BackupRepository] owns the
 * export timestamp — it is kept for symmetry with the repository wiring.
 */
class BackupViewModel(
    private val backupRepository: BackupRepository,
    private val contentResolver: ContentResolver,
    @Suppress("UnusedPrivateProperty") private val clock: Clock,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val _state = MutableStateFlow<BackupState>(BackupState.Idle)
    val state: StateFlow<BackupState> = _state.asStateFlow()

    fun export(passphrase: CharArray, confirm: CharArray, uri: Uri) {
        if (passphrase.isEmpty()) {
            passphrase.zero()
            confirm.zero()
            _state.value = BackupState.Error("Enter a passphrase for this backup.")
            return
        }
        if (!passphrase.contentEquals(confirm)) {
            passphrase.zero()
            confirm.zero()
            _state.value = BackupState.Error("The passphrases do not match. Try again.")
            return
        }
        _state.value = BackupState.Working
        scope.launch {
            try {
                val payload = backupRepository.export()
                val archive = BackupCodec.encrypt(payload, passphrase)
                val stream = contentResolver.openOutputStream(uri)
                if (stream == null) {
                    _state.value = BackupState.Error(
                        "The backup file could not be written. Choose a different place to save it and try again.",
                    )
                    return@launch
                }
                stream.use { it.write(archive) }
                _state.value = BackupState.Exported(uri)
            } catch (e: CancellationException) {
                throw e
            } catch (e: BackupException) {
                _state.value = BackupState.Error(
                    e.message ?: "The backup could not be created. Choose a different place to save it and try again.",
                )
            } catch (e: Exception) {
                _state.value = BackupState.Error("The backup could not be saved. Check the file and try again.")
            } finally {
                passphrase.zero()
                confirm.zero()
            }
        }
    }

    fun restore(passphrase: CharArray, uri: Uri) {
        if (passphrase.isEmpty()) {
            passphrase.zero()
            _state.value = BackupState.Error("Enter the passphrase for this backup.")
            return
        }
        _state.value = BackupState.Working
        scope.launch {
            try {
                val archive = readArchive(uri)
                if (archive == null) {
                    _state.value = BackupState.Error(
                        "The backup file could not be read. Choose the backup file again and try again.",
                    )
                    return@launch
                }
                val payload = BackupCodec.decrypt(archive, passphrase)
                backupRepository.restore(payload)
                _state.value = BackupState.Restored
            } catch (e: CancellationException) {
                throw e
            } catch (e: ArchiveTooLarge) {
                _state.value = BackupState.Error("The backup file is too large to restore.")
            } catch (e: BackupException) {
                _state.value = BackupState.Error(
                    e.message ?: "The backup could not be restored. Nothing on this device was changed. " +
                        "Check the passphrase and file, then try again.",
                )
            } catch (e: Exception) {
                _state.value = BackupState.Error(
                    "The backup could not be restored. Nothing on this device was changed. " +
                        "Check the passphrase and file, then try again.",
                )
            } finally {
                passphrase.zero()
            }
        }
    }

    // Reads the picked document in bounded chunks so a large non-backup file cannot exhaust
    // the heap before the codec ever sees it.
    private fun readArchive(uri: Uri): ByteArray? {
        val stream = contentResolver.openInputStream(uri) ?: return null
        return stream.use { input ->
            val out = ByteArrayOutputStream()
            val buffer = ByteArray(READ_CHUNK_BYTES)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                if (out.size() + read > MAX_ARCHIVE_BYTES) throw ArchiveTooLarge()
                out.write(buffer, 0, read)
            }
            out.toByteArray()
        }
    }

    private class ArchiveTooLarge : Exception()

    private fun CharArray.zero() {
        fill(Char(0))
    }

    private companion object {
        const val MAX_ARCHIVE_BYTES = 64 * 1024 * 1024
        const val READ_CHUNK_BYTES = 64 * 1024
    }
}
