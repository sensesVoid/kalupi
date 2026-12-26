package id.kalupi.data.update

import android.content.Context
import android.content.SharedPreferences
import java.io.ByteArrayInputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Test
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class AppUpdateRepositoryTest {

    private lateinit var context: Context
    private lateinit var prefs: SharedPreferences
    private var now = 3_000_000_000_000L

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        prefs = context.getSharedPreferences("kalupi_update_test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        now = 3_000_000_000_000L
    }

    private fun repository(
        open: (URL) -> HttpURLConnection = { FakeConnection(404) },
    ) = AppUpdateRepository(
        context = context,
        prefs = prefs,
        currentVersion = "0.1.0",
        now = { now },
        openConnection = open,
    )

    @Test
    fun `isNewerVersion compares dotted numbers`() {
        assertTrue(isNewerVersion("0.2.0", "0.1.0"))
        assertTrue(isNewerVersion("v0.2.0", "0.1.9"))
        assertTrue(isNewerVersion("0.1.10", "0.1.9"))
        assertTrue(isNewerVersion("1.0", "0.9.9"))
        assertFalse(isNewerVersion("0.1.0", "0.1.0"))
        assertFalse(isNewerVersion("0.1.0", "0.2.0"))
        assertFalse(isNewerVersion("0.2.0", "0.2.0-beta"))
    }

    @Test
    fun `parseLatestRelease picks the first https apk asset`() {
        val json = """
            {
              "tag_name": "v0.2.0",
              "assets": [
                {"name": "notes.txt", "browser_download_url": "https://example.test/notes.txt"},
                {"name": "app.apk", "browser_download_url": "https://github.com/sensesVoid/kalupi/releases/download/v0.2.0/app-release.apk"}
              ]
            }
        """.trimIndent()
        val update = parseLatestRelease(json)
        assertEquals("0.2.0", update!!.version)
        assertEquals(
            "https://github.com/sensesVoid/kalupi/releases/download/v0.2.0/app-release.apk",
            update.downloadUrl,
        )
    }

    @Test
    fun `parseLatestRelease rejects a cleartext asset and missing apk`() {
        val cleartext = """
            {"tag_name":"v0.2.0","assets":[{"browser_download_url":"http://example.test/app.apk"}]}
        """.trimIndent()
        assertNull(parseLatestRelease(cleartext))

        val noApk = """
            {"tag_name":"v0.2.0","assets":[{"browser_download_url":"https://example.test/notes.txt"}]}
        """.trimIndent()
        assertNull(parseLatestRelease(noApk))
    }

    @Test
    fun `check returns available when the latest release is newer`() = runBlocking {
        val body = """
            {"tag_name":"v0.2.0","assets":[{"browser_download_url":"https://example.test/kalupi-0.2.0.apk"}]}
        """.trimIndent()
        val repo = repository { FakeConnection(200, body.toByteArray()) }

        val result = repo.check()

        assertTrue(result is UpdateCheckResult.Available)
        val available = result as UpdateCheckResult.Available
        assertEquals("0.1.0", available.currentVersion)
        assertEquals("0.2.0", available.update.version)
    }

    @Test
    fun `check returns up to date when the latest release is the same version`() = runBlocking {
        val body = """
            {"tag_name":"v0.1.0","assets":[{"browser_download_url":"https://example.test/kalupi-0.1.0.apk"}]}
        """.trimIndent()
        val repo = repository { FakeConnection(200, body.toByteArray()) }

        val result = repo.check()

        assertEquals(UpdateCheckResult.UpToDate("0.1.0"), result)
    }

    @Test
    fun `check returns no release on 404`() = runBlocking {
        val repo = repository { FakeConnection(404) }

        assertEquals(UpdateCheckResult.NoRelease, repo.check())
    }

    @Test
    fun `check fails on a server error`() = runBlocking {
        val repo = repository { FakeConnection(500) }

        val error = runCatching { repo.check() }.exceptionOrNull()

        assertTrue(error is IOException)
    }

    @Test
    fun `check fails when the release has no apk`() = runBlocking {
        val body = """{"tag_name":"v0.2.0","assets":[]}"""
        val repo = repository { FakeConnection(200, body.toByteArray()) }

        val error = runCatching { repo.check() }.exceptionOrNull()

        assertTrue(error is IOException)
    }

    @Test
    fun `download saves the apk under the updates cache folder`() = runBlocking {
        val repo = repository { FakeConnection(200, "apk-bytes".toByteArray()) }

        val file = repo.download(AvailableUpdate("0.2.0", "https://example.test/kalupi-0.2.0.apk"))

        assertTrue(file.exists())
        assertEquals("apk-bytes", file.readText())
        assertEquals("updates", file.parentFile!!.name)
    }

    @Test
    fun `download refuses a cleartext link`() = runBlocking {
        val repo = repository()
        val failed = runCatching {
            repo.download(AvailableUpdate("0.2.0", "http://example.test/kalupi-0.2.0.apk"))
        }.isFailure

        assertTrue(failed)
    }

    @Test
    fun `default mode is manual and does not auto check`() {
        val repo = repository()

        assertEquals(UpdateMode.MANUAL, repo.mode.value)
        assertFalse(repo.shouldAutoCheck())
    }

    @Test
    fun `auto mode checks once a day and the mode persists`() {
        val repo = repository()
        repo.setMode(UpdateMode.AUTO)
        assertTrue(repo.shouldAutoCheck())

        prefs.edit().putLong("last_check_millis", now).commit()
        assertFalse(repo.shouldAutoCheck())

        now += 24L * 60 * 60 * 1000
        assertTrue(repo.shouldAutoCheck())

        assertEquals(UpdateMode.AUTO, repository().mode.value)
    }

    @Test
    fun `auto update does nothing in manual mode and makes no network call`() = runBlocking {
        val repo = repository { error("network must not be called") }

        assertNull(repo.autoUpdateIntentIfDue())
    }
}

private class FakeConnection(
    private val status: Int,
    private val body: ByteArray = ByteArray(0),
) : HttpURLConnection(URL("https://api.github.com/test")) {
    override fun connect() {}
    override fun disconnect() {}
    override fun usingProxy(): Boolean = false
    override fun getResponseCode(): Int = status
    override fun getInputStream(): InputStream = ByteArrayInputStream(body)
}
