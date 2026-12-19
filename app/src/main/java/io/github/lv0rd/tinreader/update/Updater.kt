package io.github.lv0rd.tinreader.update

import io.github.lv0rd.tinreader.R
import io.github.lv0rd.tinreader.ui.tr

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** A version published on GitHub Releases. */
data class Release(val version: String, val notes: String, val apkUrl: String, val apkSize: Long, val pageUrl: String)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val progress: Float) : UpdateState
    data class ReadyToInstall(val release: Release, val file: File) : UpdateState
    data class Failed(val message: String) : UpdateState
}

/**
 * Checks GitHub Releases for a newer TinReader, downloads the APK and hands it to Android's installer.
 * It only ever talks to GitHub (api.github.com and GitHub's download servers), and only when you
 * check or when automatic checks are on.
 */
class Updater(private val context: Context) {
    companion object {
        const val REPO = "lV0rd/TinReader"
        const val RELEASES_PAGE = "https://github.com/$REPO/releases"
        private const val DAY_MS = 24 * 60 * 60 * 1000L
    }

    private val prefs = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    /** Set when an automatic check finds something, so the library can show the update dialog once. */
    val prompt = MutableStateFlow(false)

    val currentVersion: String =
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "0"

    var autoCheck: Boolean
        get() = prefs.getBoolean("auto", true)
        set(value) { prefs.edit().putBoolean("auto", value).apply() }

    /** On launch: check at most once a day, if automatic checks are on. Stays quiet unless there's an update. */
    fun checkOnLaunch() {
        if (!autoCheck) return
        val last = prefs.getLong("lastCheck", 0)
        if (System.currentTimeMillis() - last < DAY_MS) return
        check(automatic = true)
    }

    fun check(automatic: Boolean = false) {
        if (_state.value is UpdateState.Checking || _state.value is UpdateState.Downloading) return
        job?.cancel()
        job = scope.launch {
            _state.value = UpdateState.Checking
            val result = runCatching { withContext(Dispatchers.IO) { fetchLatest() } }
            prefs.edit().putLong("lastCheck", System.currentTimeMillis()).apply()
            result.fold(
                onSuccess = { release ->
                    when {
                        release == null || !isNewer(release.version, currentVersion) -> _state.value = UpdateState.UpToDate
                        automatic && prefs.getString("skipped", null) == release.version -> _state.value = UpdateState.Idle
                        else -> {
                            _state.value = UpdateState.Available(release)
                            if (automatic) prompt.value = true
                        }
                    }
                },
                onFailure = { e ->
                    _state.value = if (automatic) UpdateState.Idle else UpdateState.Failed(e.message ?: tr(R.string.couldnt_reach_github))
                },
            )
        }
    }

    /** Don't offer this version again automatically (you can still update from About & updates). */
    fun skip(release: Release) {
        prefs.edit().putString("skipped", release.version).apply()
        _state.value = UpdateState.Idle
    }

    fun download(release: Release) {
        job?.cancel()
        job = scope.launch {
            _state.value = UpdateState.Downloading(release, 0f)
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val dir = File(context.cacheDir, "updates").apply { mkdirs() }
                    dir.listFiles()?.forEach { it.delete() }
                    val file = File(dir, "TinReader-${release.version}.apk")
                    val conn = open(release.apkUrl)
                    try {
                        if (conn.responseCode !in 200..299) error(tr(R.string.download_failed_http, conn.responseCode))
                        val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.apkSize
                        var read = 0L
                        var lastShown = 0f
                        conn.inputStream.use { input ->
                            file.outputStream().use { out ->
                                val buf = ByteArray(64 * 1024)
                                while (isActive) {
                                    val n = input.read(buf)
                                    if (n < 0) break
                                    out.write(buf, 0, n)
                                    read += n
                                    if (total > 0) {
                                        val p = read.toFloat() / total
                                        if (p - lastShown >= 0.01f) {
                                            lastShown = p
                                            _state.value = UpdateState.Downloading(release, p)
                                        }
                                    }
                                }
                            }
                        }
                        if (total > 0 && read != total) error(tr(R.string.download_incomplete))
                    } finally {
                        conn.disconnect()
                    }
                    file
                }
            }
            result.fold(
                onSuccess = { file ->
                    _state.value = UpdateState.ReadyToInstall(release, file)
                    install(file)
                },
                onFailure = { e -> _state.value = UpdateState.Failed(e.message ?: tr(R.string.download_failed)) },
            )
        }
    }

    fun cancel() {
        job?.cancel()
        _state.value = UpdateState.Idle
    }

    /** True if Android lets TinReader install apps (asked once, in system settings). */
    fun canInstall(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    /** Opens the system screen where you allow TinReader to install updates. */
    fun installPermissionIntent(): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Opens Android's installer for the downloaded APK. Android shows its own confirmation. */
    fun install(file: File) {
        if (!canInstall()) return
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    private fun open(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "TinReader/$currentVersion")
        }

    private fun fetchLatest(): Release? {
        val conn = open("https://api.github.com/repos/$REPO/releases/latest")
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        try {
            when (conn.responseCode) {
                200 -> Unit
                404 -> error(tr(R.string.no_releases))
                403, 429 -> error(tr(R.string.github_rate_limited))
                else -> error(tr(R.string.github_error_http, conn.responseCode))
            }
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val assets = json.optJSONArray("assets")
            var apkUrl: String? = null
            var size = 0L
            if (assets != null) for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name").endsWith(".apk", ignoreCase = true)) {
                    apkUrl = a.getString("browser_download_url")
                    size = a.optLong("size")
                    break
                }
            }
            apkUrl ?: return null
            return Release(
                version = json.getString("tag_name").removePrefix("v"),
                notes = json.optString("body").trim(),
                apkUrl = apkUrl,
                apkSize = size,
                pageUrl = json.optString("html_url", RELEASES_PAGE),
            )
        } finally {
            conn.disconnect()
        }
    }

    private fun isNewer(candidate: String, current: String): Boolean {
        fun parts(v: String) = v.substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val a = parts(candidate)
        val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
