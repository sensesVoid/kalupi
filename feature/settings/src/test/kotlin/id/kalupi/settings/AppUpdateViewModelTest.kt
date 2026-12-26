package id.kalupi.settings

import android.content.Intent
import id.kalupi.data.update.AppUpdater
import id.kalupi.data.update.AvailableUpdate
import id.kalupi.data.update.UpdateCheckResult
import id.kalupi.data.update.UpdateMode
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppUpdateViewModelTest {

    private class FakeUpdater(
        var checkResult: UpdateCheckResult = UpdateCheckResult.UpToDate("0.1.0"),
        var checkError: Exception? = null,
        var downloadError: Exception? = null,
        var canInstall: Boolean = true,
    ) : AppUpdater {
        override val currentVersion: String = "0.1.0"
        private val _mode = MutableStateFlow(UpdateMode.MANUAL)
        override val mode: StateFlow<UpdateMode> = _mode
        var installIntentCalls = 0
        var permissionIntentCalls = 0

        override fun setMode(mode: UpdateMode) {
            _mode.value = mode
        }

        override suspend fun check(): UpdateCheckResult {
            checkError?.let { throw it }
            return checkResult
        }

        override suspend fun download(update: AvailableUpdate): File {
            downloadError?.let { throw it }
            return File("kalupi-${update.version}.apk")
        }

        override fun canInstallPackages(): Boolean = canInstall
        override fun installIntent(apk: File): Intent {
            installIntentCalls++
            return Intent("id.kalupi.test.INSTALL")
        }
        override fun unknownSourcesSettingsIntent(): Intent {
            permissionIntentCalls++
            return Intent("id.kalupi.test.PERMISSION")
        }
    }

    private val testScope = CoroutineScope(Dispatchers.Unconfined)

    @Test
    fun `state starts at the current version in manual mode`() {
        val viewModel = AppUpdateViewModel(FakeUpdater())

        val state = viewModel.state.value
        assertEquals("0.1.0", state.currentVersion)
        assertEquals(UpdateMode.MANUAL, state.mode)
        assertEquals(AppUpdateStage.IDLE, state.stage)
    }

    @Test
    fun `check reports an available version`() = runBlocking {
        val updater = FakeUpdater(
            checkResult = UpdateCheckResult.Available(
                "0.1.0",
                AvailableUpdate("0.2.0", "https://example.test/kalupi-0.2.0.apk"),
            ),
        )
        val viewModel = AppUpdateViewModel(updater, scope = testScope)

        viewModel.check()
        yield()

        val state = viewModel.state.value
        assertEquals(AppUpdateStage.AVAILABLE, state.stage)
        assertEquals("0.2.0", state.availableVersion)
    }

    @Test
    fun `check reports up to date and error states`() = runBlocking {
        val upToDate = AppUpdateViewModel(FakeUpdater(), scope = testScope)
        upToDate.check()
        yield()
        assertEquals(AppUpdateStage.UP_TO_DATE, upToDate.state.value.stage)
        assertEquals("You have the latest version.", upToDate.state.value.message)

        val failing = AppUpdateViewModel(FakeUpdater(checkError = IOException("offline")), scope = testScope)
        failing.check()
        yield()
        assertEquals(AppUpdateStage.ERROR, failing.state.value.stage)
    }

    @Test
    fun `download installs at once when install permission is granted`() = runBlocking {
        val updater = FakeUpdater(
            checkResult = UpdateCheckResult.Available(
                "0.1.0",
                AvailableUpdate("0.2.0", "https://example.test/kalupi-0.2.0.apk"),
            ),
        )
        val viewModel = AppUpdateViewModel(updater, scope = testScope)
        val events = mutableListOf<Intent>()
        val collector = launch(start = CoroutineStart.UNDISPATCHED) {
            viewModel.events.collect { events.add(it) }
        }

        viewModel.check()
        yield()
        viewModel.downloadAndInstall()
        yield()

        assertEquals(AppUpdateStage.READY_TO_INSTALL, viewModel.state.value.stage)
        assertEquals(1, updater.installIntentCalls)
        assertEquals(listOf("id.kalupi.test.INSTALL"), events.map { it.action })
        collector.cancel()
    }

    @Test
    fun `missing install permission asks for it and continues after the user returns`() = runBlocking {
        val updater = FakeUpdater(
            checkResult = UpdateCheckResult.Available(
                "0.1.0",
                AvailableUpdate("0.2.0", "https://example.test/kalupi-0.2.0.apk"),
            ),
            canInstall = false,
        )
        val viewModel = AppUpdateViewModel(updater, scope = testScope)

        viewModel.check()
        yield()
        viewModel.downloadAndInstall()
        yield()
        assertEquals(AppUpdateStage.NEEDS_PERMISSION, viewModel.state.value.stage)
        assertEquals(0, updater.installIntentCalls)

        updater.canInstall = true
        viewModel.refreshPermission()
        assertEquals(AppUpdateStage.READY_TO_INSTALL, viewModel.state.value.stage)

        viewModel.install()
        yield()
        assertEquals(1, updater.installIntentCalls)
    }

    @Test
    fun `download failure shows an error and keeps no pending update`() = runBlocking {
        val updater = FakeUpdater(
            checkResult = UpdateCheckResult.Available(
                "0.1.0",
                AvailableUpdate("0.2.0", "https://example.test/kalupi-0.2.0.apk"),
            ),
            downloadError = IOException("offline"),
        )
        val viewModel = AppUpdateViewModel(updater, scope = testScope)

        viewModel.check()
        yield()
        viewModel.downloadAndInstall()
        yield()

        assertEquals(AppUpdateStage.ERROR, viewModel.state.value.stage)
        viewModel.install()
        assertEquals(0, updater.installIntentCalls)
    }

    @Test
    fun `switching the mode updates the choice`() {
        val updater = FakeUpdater()
        val viewModel = AppUpdateViewModel(updater)

        viewModel.setMode(UpdateMode.AUTO)

        assertEquals(UpdateMode.AUTO, viewModel.state.value.mode)
        assertEquals(UpdateMode.AUTO, updater.mode.value)
        assertTrue(viewModel.state.value.message == null)
    }
}
