package id.kalupi.data.update

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

const val LATEST_RELEASE_URL = "https://api.github.com/repos/sensesVoid/kalupi/releases/latest"

private const val KEY_MODE = "mode"
private const val KEY_LAST_CHECK = "last_check_millis"
private const val TIMEOUT_MS = 20_000
private const val MAX_METADATA_BYTES = 256 * 1024
private const val MAX_APK_BYTES = 150 * 1024 * 1024
private const val AUTO_CHECK_INTERVAL_MS = 24L * 60 * 60 * 1000

enum class UpdateMode { MANUAL, AUTO }

data class AvailableUpdate(val version: String, val downloadUrl: String)

sealed interface UpdateCheckResult {
    data class UpToDate(val currentVersion: String) : UpdateCheckResult
    data class Available(val currentVersion: String, val update: AvailableUpdate) : UpdateCheckResult
    data object NoRelease : UpdateCheckResult
}

interface AppUpdater {
    val currentVersion: String
    val mode: StateFlow<UpdateMode>
    fun setMode(mode: UpdateMode)
    suspend fun check(): UpdateCheckResult
    suspend fun download(update: AvailableUpdate): File
    fun canInstallPackages(): Boolean
    fun installIntent(apk: File): Intent
    fun unknownSourcesSettingsIntent(): Intent
}

// Returns true only when candidate is a higher dotted-number version than current.
internal fun isNewerVersion(candidate: String, current: String): Boolean {
    val a = versionParts(candidate)
    val b = versionParts(current)
    for (i in 0 until maxOf(a.size, b.size)) {
        val left = a.getOrElse(i) { 0 }
        val right = b.getOrElse(i) { 0 }
        if (left != right) return left > right
    }
    return false
}

private fun versionParts(version: String): List<Int> =
    version.trim().removePrefix("v").removePrefix("V")
        .substringBefore('-')
        .split('.')
        .map { part -> part.takeWhile { it.isDigit() }.toIntOrNull() ?: 0 }

// Reads tag_name and the first https .apk asset from a GitHub "latest release" JSON body.
internal fun parseLatestRelease(json: String): AvailableUpdate? {
    val root = JSONObject(json)
    val version = root.optString("tag_name").trim().removePrefix("v").removePrefix("V")
    if (version.isEmpty()) return null
    val assets = root.optJSONArray("assets") ?: return null
    for (i in 0 until assets.length()) {
        val asset = assets.optJSONObject(i) ?: continue
        val url = asset.optString("browser_download_url")
        if (url.startsWith("https://") && url.endsWith(".apk", ignoreCase = true)) {
            return AvailableUpdate(version, url)
        }
    }
    return null
}

private fun readLimited(input: InputStream, maxBytes: Int): ByteArray {
    val out = ByteArrayOutputStream()
    val buffer = ByteArray(8 * 1024)
    input.use { stream ->
        while (true) {
            val read = stream.read(buffer)
            if (read < 0) break
            if (out.size() + read > maxBytes) throw IOException("Response is too large")
            out.write(buffer, 0, read)
        }
    }
    return out.toByteArray()
}

class AppUpdateRepository(
    private val context: Context,
    private val prefs: SharedPreferences,
    override val currentVersion: String,
    private val now: () -> Long = System::currentTimeMillis,
    private val apiUrl: String = LATEST_RELEASE_URL,
    private val openConnection: (URL) -> HttpURLConnection = { it.openConnection() as HttpURLConnection },
) : AppUpdater {

    private val _mode = MutableStateFlow(loadMode())
    override val mode: StateFlow<UpdateMode> = _mode.asStateFlow()

    override fun setMode(mode: UpdateMode) {
        prefs.edit().putString(KEY_MODE, mode.name).apply()
        _mode.value = mode
    }

    // True when automatic updating is on and the last check attempt is at least a day old.
    fun shouldAutoCheck(): Boolean {
        if (_mode.value != UpdateMode.AUTO) return false
        return now() - prefs.getLong(KEY_LAST_CHECK, 0L) >= AUTO_CHECK_INTERVAL_MS
    }

    override suspend fun check(): UpdateCheckResult = withContext(Dispatchers.IO) {
        // Record the attempt first, so an offline start does not retry on every launch.
        prefs.edit().putLong(KEY_LAST_CHECK, now()).apply()
        var connection: HttpURLConnection? = null
        try {
            connection = openConnection(URL(apiUrl)).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "Kalupi")
            }
            val status = connection.responseCode
            if (status == HttpURLConnection.HTTP_NOT_FOUND) return@withContext UpdateCheckResult.NoRelease
            if (status !in 200..299) throw IOException("Update check failed (HTTP $status)")
            val body = readLimited(connection.inputStream, MAX_METADATA_BYTES).toString(Charsets.UTF_8)
            val latest = try {
                parseLatestRelease(body)
            } catch (e: JSONException) {
                throw IOException("Update check returned an invalid reply", e)
            } ?: throw IOException("The latest release has no APK file")
            if (isNewerVersion(latest.version, currentVersion)) {
                UpdateCheckResult.Available(currentVersion, latest)
            } else {
                UpdateCheckResult.UpToDate(currentVersion)
            }
        } finally {
            connection?.disconnect()
        }
    }

    override suspend fun download(update: AvailableUpdate): File = withContext(Dispatchers.IO) {
        require(update.downloadUrl.startsWith("https://")) { "The update link must use https" }
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val safeVersion = update.version.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val target = File(dir, "kalupi-$safeVersion.apk")
        val temp = File(dir, "kalupi-$safeVersion.apk.part")
        temp.delete()
        var connection: HttpURLConnection? = null
        try {
            connection = openConnection(URL(update.downloadUrl)).apply {
                requestMethod = "GET"
                connectTimeout = TIMEOUT_MS
                readTimeout = TIMEOUT_MS
                setRequestProperty("User-Agent", "Kalupi")
            }
            val status = connection.responseCode
            if (status !in 200..299) throw IOException("Download failed (HTTP $status)")
            var total = 0L
            connection.inputStream.use { input ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > MAX_APK_BYTES) throw IOException("The update file is too large")
                        output.write(buffer, 0, read)
                    }
                }
            }
            if (total == 0L) throw IOException("The update file is empty")
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) throw IOException("Could not save the update file")
            target
        } catch (e: Exception) {
            temp.delete()
            throw e
        } finally {
            connection?.disconnect()
        }
    }

    override fun canInstallPackages(): Boolean = context.packageManager.canRequestPackageInstalls()

    override fun installIntent(apk: File): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", apk)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    override fun unknownSourcesSettingsIntent(): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}"),
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }

    // Automatic mode: check at most once a day, download, and return the intent to start.
    // Returns null when nothing should be shown (manual mode, not due, up to date, or offline).
    suspend fun autoUpdateIntentIfDue(): Intent? {
        if (!shouldAutoCheck()) return null
        return try {
            val result = check()
            if (result is UpdateCheckResult.Available) {
                val apk = download(result.update)
                if (canInstallPackages()) installIntent(apk) else unknownSourcesSettingsIntent()
            } else {
                null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    private fun loadMode(): UpdateMode = runCatching {
        val raw = prefs.getString(KEY_MODE, null)
        UpdateMode.entries.firstOrNull { it.name == raw } ?: UpdateMode.MANUAL
    }.getOrDefault(UpdateMode.MANUAL)
}
