package io.github.lv0rd.tinreader.backup

import android.content.Context
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.net.Uri
import androidx.room.withTransaction
import io.github.lv0rd.tinreader.AppContainer
import io.github.lv0rd.tinreader.data.Book
import io.github.lv0rd.tinreader.data.BookShelf
import io.github.lv0rd.tinreader.data.Bookmark
import io.github.lv0rd.tinreader.data.Highlight
import io.github.lv0rd.tinreader.data.CharacterNote
import io.github.lv0rd.tinreader.data.Series
import io.github.lv0rd.tinreader.data.Shelf
import io.github.lv0rd.tinreader.data.bookKey
import io.github.lv0rd.tinreader.data.removedBookId
import io.github.lv0rd.tinreader.data.removedId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.readium.r2.shared.publication.services.cover
import java.io.File
import java.io.OutputStream
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

data class RestoreResult(val booksMatched: Int, val booksAdded: Int, val booksMissing: Int, val highlights: Int, val bookmarks: Int)

/**
 * Backups: one .zip with your library (books' details, shelves and their order, reading positions,
 * highlights, notes, bookmarks, reading stats and settings), and optionally the book files themselves.
 *
 * Restoring merges into what's already on the phone: nothing is deleted, the furthest-read position wins,
 * and highlights already there aren't doubled. Books are recognized by title, author and format.
 */
class BackupManager(private val context: Context, private val container: AppContainer) {

    private val db get() = container.db
    private val booksDir get() = File(context.filesDir, "books").apply { mkdirs() }
    private val coversDir get() = File(context.filesDir, "covers").apply { mkdirs() }

    // ---- Export ----

    suspend fun export(out: OutputStream, includeFiles: Boolean) = withContext(Dispatchers.IO) {
        db.statsDao().orphans().forEach { db.statsDao().reassign(it, -it - 1) }
        val seriesNames = db.seriesDao().all().associate { it.id to it.name }
        val books = db.bookDao().all()
        val json = JSONObject()
            .put("app", "TinReader")
            .put("format", 1)
            .put("exportedAt", System.currentTimeMillis())
        val readerPrefs = prefs("reader_settings")

        ZipOutputStream(out.buffered()).use { zip ->
            val arr = JSONArray()
            for (b in books) {
                val o = JSONObject()
                    .put("id", b.id).put("title", b.title).put("author", b.author).put("format", b.format)
                    .put("progression", b.progression).put("locatorJson", b.locatorJson)
                    .put("addedAt", b.addedAt).put("lastOpenedAt", b.lastOpenedAt).put("sortOrder", b.sortOrder)
                    .put("finishedAt", b.finishedAt).put("sourceUri", b.sourceUri)
                    // Added in 1.1; older versions skip these.
                    .put("series", b.seriesId?.let { seriesNames[it] }).put("seriesPosition", b.seriesPosition)
                    .put("theme", readerPrefs.getString("book_theme_${b.id}", null))
                if (includeFiles) {
                    val ext = if (b.filePath.isNotEmpty()) b.filePath.substringAfterLast('.', b.format) else b.format
                    val path = "books/${b.id}.$ext"
                    val copied = runCatching {
                        val input = if (b.filePath.isNotEmpty()) File(b.filePath).inputStream()
                        else context.contentResolver.openInputStream(Uri.parse(b.sourceUri!!))
                        input?.use { inp ->
                            zip.putNextEntry(ZipEntry(path))
                            inp.copyTo(zip)
                            zip.closeEntry()
                            true
                        } ?: false
                    }.getOrDefault(false)
                    if (copied) o.put("file", path)
                    b.coverPath?.let { File(it) }?.takeIf { it.exists() }?.let { cover ->
                        val cp = "covers/${b.id}.jpg"
                        zip.putNextEntry(ZipEntry(cp))
                        cover.inputStream().use { it.copyTo(zip) }
                        zip.closeEntry()
                        o.put("cover", cp)
                    }
                }
                arr.put(o)
            }
            json.put("books", arr)
            json.put("shelves", JSONArray().apply {
                db.shelfDao().allShelves().forEach { put(JSONObject().put("id", it.id).put("name", it.name).put("createdAt", it.createdAt).put("position", it.position)) }
            })
            json.put("links", JSONArray().apply {
                db.shelfDao().allLinks().forEach { put(JSONObject().put("bookId", it.bookId).put("shelfId", it.shelfId).put("position", it.position)) }
            })
            json.put("highlights", JSONArray().apply {
                db.highlightDao().all().forEach {
                    put(JSONObject().put("bookId", it.bookId).put("locatorJson", it.locatorJson).put("text", it.text).put("color", it.color)
                        .put("note", it.note).put("chapter", it.chapter).put("progression", it.progression).put("createdAt", it.createdAt))
                }
            })
            json.put("bookmarks", JSONArray().apply {
                db.bookmarkDao().all().forEach {
                    put(JSONObject().put("bookId", it.bookId).put("locatorJson", it.locatorJson).put("chapter", it.chapter)
                        .put("progression", it.progression).put("createdAt", it.createdAt))
                }
            })
            json.put("days", JSONArray().apply {
                db.statsDao().all().forEach { put(JSONObject().put("day", it.day).put("bookId", it.bookId).put("seconds", it.seconds).put("pages", it.pages)) }
            })
            json.put("characters", JSONArray().apply {
                db.characterDao().all().forEach {
                    put(JSONObject().put("bookId", it.bookId).put("name", it.name).put("note", it.note).put("createdAt", it.createdAt).put("updatedAt", it.updatedAt))
                }
            })
            if (includeFiles) container.fonts.files().forEach { f ->
                zip.putNextEntry(ZipEntry("fonts/${f.name}"))
                f.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
            json.put("settings", JSONObject().apply {
                for (name in SETTINGS_FILES) put(name, dumpPrefs(prefs(name)))
            })

            zip.putNextEntry(ZipEntry(JSON_NAME))
            zip.write(json.toString(1).toByteArray())
            zip.closeEntry()
        }
    }

    // ---- Restore ----

    suspend fun restore(uri: Uri, restoreSettings: Boolean): RestoreResult = withContext(Dispatchers.IO) {
        val temp = File(context.cacheDir, "restore-${UUID.randomUUID()}.zip")
        try {
            (context.contentResolver.openInputStream(uri) ?: error("Can't read the backup")).use { inp ->
                temp.outputStream().use { inp.copyTo(it) }
            }
            restore(temp, restoreSettings)
        } finally {
            temp.delete()
        }
    }

    suspend fun restore(file: File, restoreSettings: Boolean): RestoreResult = withContext(Dispatchers.IO) {
        ZipFile(file).use { zip ->
            val entry = zip.getEntry(JSON_NAME) ?: error("This isn't a TinReader backup")
            val json = JSONObject(zip.getInputStream(entry).bufferedReader().readText())
            require(json.optString("app") == "TinReader") { "This isn't a TinReader backup" }
            merge(json, zip, restoreSettings)
        }
    }

    private suspend fun merge(json: JSONObject, zip: ZipFile, restoreSettings: Boolean): RestoreResult {
        val bookDao = db.bookDao()
        val local = bookDao.all()
        val byUri = local.filter { it.sourceUri != null }.associateBy { it.sourceUri!! }
        val byKey = local.associateBy { bookKey(it.title, it.author, it.format) }
        val idMap = mutableMapOf<Long, Long>()
        val themes = mutableMapOf<Long, String>()
        val missingIds = mutableMapOf<Long, Long>()
        val inSeries = mutableListOf<Triple<Long, String, Long>>()
        var matched = 0; var added = 0; var missing = 0

        val books = json.optJSONArray("books") ?: JSONArray()
        for (i in 0 until books.length()) {
            val o = books.getJSONObject(i)
            val title = o.getString("title")
            val author = o.optStringOrNull("author")
            val format = o.getString("format")
            val existing = o.optStringOrNull("sourceUri")?.let { byUri[it] } ?: byKey[bookKey(title, author, format)]
            val localId: Long
            if (existing != null) {
                matched++
                localId = existing.id
                val theirOpened = o.optLongOrNull("lastOpenedAt") ?: 0L
                var updated: Book = existing
                if (theirOpened > (existing.lastOpenedAt ?: 0L)) {
                    updated = updated.copy(
                        progression = o.optDouble("progression", existing.progression),
                        locatorJson = o.optStringOrNull("locatorJson") ?: existing.locatorJson,
                        lastOpenedAt = theirOpened,
                    )
                }
                if (existing.finishedAt == null) o.optLongOrNull("finishedAt")?.let { updated = updated.copy(finishedAt = it) }
                if (updated != existing) bookDao.update(updated)
            } else {
                val filePath = o.optStringOrNull("file")?.let { zip.getEntry(it) }?.let { e ->
                    val ext = e.name.substringAfterLast('.', format)
                    val f = File(booksDir, "${UUID.randomUUID()}.$ext")
                    zip.getInputStream(e).use { inp -> f.outputStream().use { inp.copyTo(it) } }
                    f
                }
                if (filePath == null) { missing++; missingIds[o.getLong("id")] = removedBookId(bookKey(title, author, format)); continue }
                var coverPath = o.optStringOrNull("cover")?.let { zip.getEntry(it) }?.let { e ->
                    val f = File(coversDir, "${UUID.randomUUID()}.jpg")
                    zip.getInputStream(e).use { inp -> f.outputStream().use { inp.copyTo(it) } }
                    f.absolutePath
                }
                if (coverPath == null) coverPath = runCatching { extractCover(filePath) }.getOrNull()
                localId = bookDao.insert(
                    Book(
                        title = title, author = author, filePath = filePath.absolutePath, sourceUri = null, format = format,
                        coverPath = coverPath, progression = o.optDouble("progression", 0.0),
                        locatorJson = o.optStringOrNull("locatorJson"), addedAt = o.optLong("addedAt", System.currentTimeMillis()),
                        lastOpenedAt = o.optLongOrNull("lastOpenedAt"), sortOrder = o.optLong("sortOrder", System.currentTimeMillis()),
                        finishedAt = o.optLongOrNull("finishedAt"),
                    )
                )
                added++
            }
            idMap[o.getLong("id")] = localId
            o.optStringOrNull("theme")?.let { themes[localId] = it }
            if (existing?.seriesId == null) o.optStringOrNull("series")?.let { inSeries += Triple(localId, it, o.optLong("seriesPosition")) }
        }

        var highlightCount = 0
        var bookmarkCount = 0
        db.withTransaction {
            // Shelves: same name = same shelf. New shelves keep their place in your order.
            val shelfDao = db.shelfDao()
            val localShelves = shelfDao.allShelves().associateBy { it.name.trim().lowercase() }
            val shelfMap = mutableMapOf<Long, Long>()
            json.optJSONArray("shelves")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val name = o.getString("name")
                    val id = localShelves[name.trim().lowercase()]?.id
                        ?: shelfDao.insert(Shelf(name = name, createdAt = o.optLong("createdAt"), position = o.optLong("position")))
                    shelfMap[o.getLong("id")] = id
                }
            }
            json.optJSONArray("links")?.let { arr ->
                val links = (0 until arr.length()).mapNotNull { i ->
                    val o = arr.getJSONObject(i)
                    val b = idMap[o.getLong("bookId")] ?: return@mapNotNull null
                    val s = shelfMap[o.getLong("shelfId")] ?: return@mapNotNull null
                    BookShelf(bookId = b, shelfId = s, position = o.optLong("position"))
                }
                shelfDao.addBooks(links)
            }

            // Series: same name = same series. A book you already put in one stays there.
            val seriesDao = db.seriesDao()
            val seriesIds = seriesDao.all().associate { it.name.trim().lowercase() to it.id }.toMutableMap()
            for ((bookId, name, position) in inSeries) {
                val id = seriesIds.getOrPut(name.trim().lowercase()) { seriesDao.insert(Series(name = name)) }
                seriesDao.place(bookId, id, position)
            }
            val existingCharacters = db.characterDao().all().associateBy { "${it.bookId}|${it.name.trim().lowercase()}" }.toMutableMap()
            json.optJSONArray("characters")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val b = idMap[o.getLong("bookId")] ?: continue
                    val name = o.getString("name")
                    val key = "$b|${name.trim().lowercase()}"
                    val theirs = CharacterNote(bookId = b, name = name, note = o.optString("note"), createdAt = o.optLong("createdAt"), updatedAt = o.optLong("updatedAt"))
                    val mine = existingCharacters[key]
                    // The latest version of a note wins.
                    if (mine == null) existingCharacters[key] = theirs.copy(id = db.characterDao().insert(theirs))
                    else if (theirs.updatedAt > mine.updatedAt) db.characterDao().update(theirs.copy(id = mine.id))
                }
            }

            val existingHighlights = db.highlightDao().all().map { "${it.bookId}|${it.locatorJson}" }.toHashSet()
            json.optJSONArray("highlights")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val b = idMap[o.getLong("bookId")] ?: continue
                    val loc = o.getString("locatorJson")
                    if (!existingHighlights.add("$b|$loc")) continue
                    db.highlightDao().insert(
                        Highlight(
                            bookId = b, locatorJson = loc, text = o.optString("text"), color = o.optInt("color"),
                            note = o.optStringOrNull("note"), chapter = o.optStringOrNull("chapter"),
                            progression = o.optDouble("progression", 0.0), createdAt = o.optLong("createdAt"),
                        )
                    )
                    highlightCount++
                }
            }
            val existingBookmarks = db.bookmarkDao().all().map { "${it.bookId}|${it.locatorJson}" }.toHashSet()
            json.optJSONArray("bookmarks")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val b = idMap[o.getLong("bookId")] ?: continue
                    val loc = o.getString("locatorJson")
                    if (!existingBookmarks.add("$b|$loc")) continue
                    db.bookmarkDao().insert(
                        Bookmark(bookId = b, locatorJson = loc, chapter = o.optStringOrNull("chapter"), progression = o.optDouble("progression", 0.0), createdAt = o.optLong("createdAt"))
                    )
                    bookmarkCount++
                }
            }
            val here = db.bookDao().all().associate { it.removedId() to it.id }
            json.optJSONArray("days")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val theirId = o.getLong("bookId")
                    // Time on books that aren't here still counts in your totals.
                    // Ids for removed books are the same everywhere, so repeated syncs don't add up.
                    val b = idMap[theirId] ?: missingIds[theirId] ?: if (theirId < 0) here[theirId] ?: theirId else -theirId - 1
                    db.statsDao().merge(o.getLong("day"), b, o.optLong("seconds"), o.optInt("pages"))
                }
                db.statsDao().dropCopies()
            }
        }

        val fontEntries = zip.entries().asSequence().filter { it.name.startsWith("fonts/") && !it.isDirectory }.toList()
        for (e in fontEntries) zip.getInputStream(e).use { container.fonts.restore(e.name.substringAfterLast('/'), it) }

        if (restoreSettings) {
            json.optJSONObject("settings")?.let { settings ->
                for (name in SETTINGS_FILES) settings.optJSONObject(name)?.let { loadPrefs(prefs(name), it) }
            }
            container.readerPrefs.reload()
            container.appTheme.reload()
        }
        if (themes.isNotEmpty()) {
            val editor = prefs("reader_settings").edit()
            themes.forEach { (id, theme) -> editor.putString("book_theme_$id", theme) }
            editor.apply()
        }
        return RestoreResult(matched, added, missing, highlightCount, bookmarkCount)
    }

    private suspend fun extractCover(file: File): String? {
        val pub = container.openPublication(file) ?: return null
        try {
            val bmp = pub.cover() ?: return null
            val f = File(coversDir, "${UUID.randomUUID()}.jpg")
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            return f.absolutePath
        } finally {
            pub.close()
        }
    }

    // ---- Settings ----

    private fun prefs(name: String): SharedPreferences = context.getSharedPreferences(name, Context.MODE_PRIVATE)

    private fun dumpPrefs(sp: SharedPreferences): JSONObject {
        val o = JSONObject()
        sp.all.forEach { (k, v) ->
            if (k.startsWith("book_theme_")) return@forEach
            val t = when (v) {
                is Boolean -> "b"; is Int -> "i"; is Long -> "l"; is Float -> "f"; is String -> "s"
                is Set<*> -> "set"; else -> return@forEach
            }
            o.put(k, JSONObject().put("t", t).put("v", if (v is Set<*>) JSONArray(v.toList()) else v))
        }
        return o
    }

    private fun loadPrefs(sp: SharedPreferences, o: JSONObject) {
        val e = sp.edit()
        o.keys().forEach { k ->
            val item = o.optJSONObject(k) ?: return@forEach
            when (item.optString("t")) {
                "b" -> e.putBoolean(k, item.optBoolean("v"))
                "i" -> e.putInt(k, item.optInt("v"))
                "l" -> e.putLong(k, item.optLong("v"))
                "f" -> e.putFloat(k, item.optDouble("v").toFloat())
                "s" -> e.putString(k, item.optString("v"))
                "set" -> item.optJSONArray("v")?.let { a -> e.putStringSet(k, (0 until a.length()).map { a.getString(it) }.toSet()) }
            }
        }
        e.commit()
    }

    companion object {
        const val JSON_NAME = "tinreader-backup.json"
        /** Your preferences that travel with a backup (not sync passwords or update checks). */
        private val SETTINGS_FILES = listOf("reader_settings", "app_theme", "library")
    }
}

private fun JSONObject.optStringOrNull(name: String): String? = if (isNull(name) || !has(name)) null else optString(name)
private fun JSONObject.optLongOrNull(name: String): Long? = if (isNull(name) || !has(name)) null else optLong(name)
