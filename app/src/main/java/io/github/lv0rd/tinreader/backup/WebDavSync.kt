package io.github.lv0rd.tinreader.backup

import io.github.lv0rd.tinreader.R
import io.github.lv0rd.tinreader.ui.tr

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Credentials
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.MediaType.Companion.toMediaType
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

data class SyncSettings(val url: String = "", val user: String = "", val password: String = "", val auto: Boolean = false) {
    val configured get() = url.isNotBlank()
}

sealed interface SyncState {
    data object Idle : SyncState
    data object Running : SyncState
    data class Done(val message: String, val at: Long) : SyncState
    data class Failed(val message: String) : SyncState
}

/**
 * Sync through any WebDAV server you choose (Nextcloud, ownCloud, a NAS, Koofr, …). Your phones share one
 * file, TinReader/tinreader-sync.zip, in the folder you set; each sync merges it in and writes it back.
 * Book files aren't uploaded: put the same books on each phone, and TinReader matches them by title.
 */
class WebDavSync(context: Context, private val backup: BackupManager) {

    private val app = context.applicationContext
    // Kept on this phone only, and left out of Android's cloud backup (see backup_rules.xml).
    private val sp = context.getSharedPreferences("sync", Context.MODE_PRIVATE)
    private val lock = Mutex()

    val settings = MutableStateFlow(load())
    val state = MutableStateFlow<SyncState>(
        sp.getLong("lastSync", 0L).takeIf { it > 0 }?.let { SyncState.Done(tr(R.string.sync_last_ok), it) } ?: SyncState.Idle
    )

    private val client by lazy {
        OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(60, TimeUnit.SECONDS).writeTimeout(60, TimeUnit.SECONDS).build()
    }

    fun save(s: SyncSettings) {
        settings.value = s
        sp.edit().putString("url", s.url.trim()).putString("user", s.user).putString("password", s.password).putBoolean("auto", s.auto).apply()
    }

    private fun load() = SyncSettings(
        url = sp.getString("url", "") ?: "",
        user = sp.getString("user", "") ?: "",
        password = sp.getString("password", "") ?: "",
        auto = sp.getBoolean("auto", false),
    )

    private fun folder(s: SyncSettings) = s.url.trim().trimEnd('/') + "/TinReader/"
    private fun file(s: SyncSettings) = folder(s) + "tinreader-sync.zip"

    private fun request(s: SyncSettings, url: String) = Request.Builder().url(url).apply {
        if (s.user.isNotEmpty()) header("Authorization", Credentials.basic(s.user, s.password))
    }

    /** Merges the shared copy into this phone, then uploads the result. */
    suspend fun sync(): SyncState = lock.withLock {
        val s = settings.value
        if (!s.configured) return@withLock SyncState.Failed(tr(R.string.sync_not_set_up)).also { state.value = it }
        state.value = SyncState.Running
        val result = withContext(Dispatchers.IO) {
            val download = File(app.cacheDir, "sync-in-${UUID.randomUUID()}.zip")
            val upload = File(app.cacheDir, "sync-out-${UUID.randomUUID()}.zip")
            try {
                // Make sure the folder exists (servers answer 405 if it already does).
                client.newCall(request(s, folder(s)).method("MKCOL", null).build()).execute().use { r ->
                    if (r.code == 401 || r.code == 403) error(tr(R.string.sync_auth_failed))
                }
                var restored: RestoreResult? = null
                client.newCall(request(s, file(s)).get().build()).execute().use { r ->
                    when {
                        r.code == 404 -> Unit // first sync
                        r.code == 401 || r.code == 403 -> error(tr(R.string.sync_auth_failed))
                        !r.isSuccessful -> error(tr(R.string.sync_server_error, r.code))
                        else -> {
                            r.body!!.byteStream().use { inp -> download.outputStream().use { inp.copyTo(it) } }
                            restored = backup.restore(download, restoreSettings = false)
                        }
                    }
                }
                upload.outputStream().use { backup.export(it, includeFiles = false) }
                val body = upload.asRequestBody("application/zip".toMediaType())
                client.newCall(request(s, file(s)).put(body).build()).execute().use { r ->
                    if (r.code == 401 || r.code == 403) error(tr(R.string.sync_auth_failed))
                    if (!r.isSuccessful) error(tr(R.string.sync_server_error, r.code))
                }
                val now = System.currentTimeMillis()
                sp.edit().putLong("lastSync", now).apply()
                val r = restored
                SyncState.Done(
                    if (r == null) tr(R.string.sync_first_done)
                    else tr(R.string.sync_done, r.highlights, r.bookmarks),
                    now,
                )
            } catch (e: Exception) {
                SyncState.Failed(e.message ?: tr(R.string.sync_failed))
            } finally {
                download.delete()
                upload.delete()
            }
        }
        state.value = result
        result
    }

    /** Checks the address and login without changing anything. */
    suspend fun test(s: SyncSettings): String? = withContext(Dispatchers.IO) {
        runCatching {
            val body = """<?xml version="1.0"?><propfind xmlns="DAV:"><prop><resourcetype/></prop></propfind>""".toRequestBody("application/xml".toMediaType())
            client.newCall(request(s, s.url.trim().trimEnd('/') + "/").method("PROPFIND", body).header("Depth", "0").build()).execute().use { r ->
                when {
                    r.code == 401 || r.code == 403 -> tr(R.string.sync_auth_failed)
                    r.isSuccessful || r.code == 207 -> null
                    else -> tr(R.string.sync_server_error, r.code)
                }
            }
        }.getOrElse { it.message ?: tr(R.string.sync_failed) }
    }

    suspend fun syncIfAuto() {
        if (settings.value.auto && settings.value.configured) sync()
    }
}
