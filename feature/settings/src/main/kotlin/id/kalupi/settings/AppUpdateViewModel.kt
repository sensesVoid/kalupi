package id.kalupi.settings

import android.content.Intent
import id.kalupi.data.update.AppUpdater
import id.kalupi.data.update.AvailableUpdate
import id.kalupi.data.update.UpdateCheckResult
import id.kalupi.data.update.UpdateMode
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class AppUpdateStage {
    IDLE,
    CHECKING,
    UP_TO_DATE,
    AVAILABLE,
    DOWNLOADING,
    READY_TO_INSTALL,
    NEEDS_PERMISSION,
    ERROR,
}

data class AppUpdateUiState(
    val currentVersion: String,
    val mode: UpdateMode = UpdateMode.MANUAL,
    val stage: AppUpdateStage = AppUpdateStage.IDLE,
    val availableVersion: String? = null,
    val message: String? = null,
)

class AppUpdateViewModel(
    private val updater: AppUpdater,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
) {
    private val _state = MutableStateFlow(
        AppUpdateUiState(currentVersion = updater.currentVersion, mode = updater.mode.value),
    )
    val state: StateFlow<AppUpdateUiState> = _state.asStateFlow()

    private val _events = MutableSharedFlow<Intent>(extraBufferCapacity = 1)
    val events: SharedFlow<Intent> = _events.asSharedFlow()

    private var pendingUpdate: AvailableUpdate? = null
    private var pendingApk: File? = null

    init {
        scope.launch {
            updater.mode.collect { mode -> _state.update { it.copy(mode = mode) } }
        }
    }

    fun close() {
        scope.cancel()
    }

    fun setMode(mode: UpdateMode) {
        updater.setMode(mode)
        _state.update { it.copy(mode = mode) }
    }

    fun check() {
        val stage = _state.value.stage
        if (stage == AppUpdateStage.CHECKING || stage == AppUpdateStage.DOWNLOADING) return
        pendingUpdate = null
        _state.update {
            it.copy(
                stage = AppUpdateStage.CHECKING,
                availableVersion = null,
                message = "Checking for updates…",
            )
        }
        scope.launch {
            try {
                when (val result = updater.check()) {
                    is UpdateCheckResult.Available -> {
                        pendingUpdate = result.update
                        _state.update {
                            it.copy(
                                stage = AppUpdateStage.AVAILABLE,
                                availableVersion = result.update.version,
                                message = "Version ${result.update.version} is available.",
                            )
                        }
                    }
                    is UpdateCheckResult.UpToDate -> _state.update {
                        it.copy(
                            stage = AppUpdateStage.UP_TO_DATE,
                            availableVersion = null,
                            message = "You have the latest version.",
                        )
                    }
                    UpdateCheckResult.NoRelease -> _state.update {
                        it.copy(
                            stage = AppUpdateStage.UP_TO_DATE,
                            availableVersion = null,
                            message = "No update is published yet.",
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        stage = AppUpdateStage.ERROR,
                        message = "Could not check for updates. Check your internet connection and try again.",
                    )
                }
            }
        }
    }

    fun downloadAndInstall() {
        val update = pendingUpdate ?: return
        if (_state.value.stage == AppUpdateStage.DOWNLOADING) return
        _state.update {
            it.copy(
                stage = AppUpdateStage.DOWNLOADING,
                message = "Downloading version ${update.version}…",
            )
        }
        scope.launch {
            try {
                val apk = updater.download(update)
                pendingApk = apk
                if (updater.canInstallPackages()) {
                    _state.update {
                        it.copy(
                            stage = AppUpdateStage.READY_TO_INSTALL,
                            message = "Downloaded version ${update.version}. Tap Install update to continue.",
                        )
                    }
                    _events.emit(updater.installIntent(apk))
                } else {
                    _state.update {
                        it.copy(
                            stage = AppUpdateStage.NEEDS_PERMISSION,
                            message = "Allow Kalupi to install apps, then tap Install update.",
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update {
                    it.copy(
                        stage = AppUpdateStage.ERROR,
                        message = "Could not download the update. Check your internet connection and try again.",
                    )
                }
            }
        }
    }

    fun install() {
        val apk = pendingApk ?: return
        if (!updater.canInstallPackages()) {
            _state.update {
                it.copy(
                    stage = AppUpdateStage.NEEDS_PERMISSION,
                    message = "Allow Kalupi to install apps, then tap Install update.",
                )
            }
            return
        }
        scope.launch { _events.emit(updater.installIntent(apk)) }
    }

    fun openInstallPermissionSettings() {
        scope.launch { _events.emit(updater.unknownSourcesSettingsIntent()) }
    }

    // The user may return from system settings after allowing installs.
    fun refreshPermission() {
        if (_state.value.stage == AppUpdateStage.NEEDS_PERMISSION && updater.canInstallPackages()) {
            _state.update {
                it.copy(
                    stage = AppUpdateStage.READY_TO_INSTALL,
                    message = "Permission granted. Tap Install update to continue.",
                )
            }
        }
    }
}
