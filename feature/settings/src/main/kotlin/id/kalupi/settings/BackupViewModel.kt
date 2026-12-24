package id.kalupi.settings

import android.content.ContentResolver
import android.net.Uri
import id.kalupi.data.backup.BackupCodec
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
                val archive = contentResolver.openInputStream(uri)?.use { it.readBytes() }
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

    private fun CharArray.zero() {
        fill(Char(0))
    }
}
