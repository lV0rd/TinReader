package io.github.lv0rd.tinreader.data

import io.github.lv0rd.tinreader.R
import io.github.lv0rd.tinreader.ui.tr

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.OpenableColumns
import io.github.lv0rd.tinreader.AppContainer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.cover
import java.io.File
import java.util.UUID
import io.github.lv0rd.tinreader.data.convert.Converters
import io.github.lv0rd.tinreader.data.convert.DrmException

/** Adds books to the library: either copies a picked file, or references a file in a scanned folder in place. */
class BookImporter(private val context: Context, private val container: AppContainer) {

    private val booksDir get() = File(context.filesDir, "books").apply { mkdirs() }
    private val coversDir get() = File(context.filesDir, "covers").apply { mkdirs() }

    /** Books removed by the user from a scanned folder, so a rescan doesn't bring them back. */
    private val excluded = context.getSharedPreferences("excluded_sources", Context.MODE_PRIVATE)

    fun isExcluded(sourceUri: String) = excluded.contains(sourceUri)

    /** Single file picked by the user: copied into private storage. */
    suspend fun import(uri: Uri): Result<Book> = withContext(Dispatchers.IO) {
        runCatching {
            val name = displayName(uri) ?: "book"
            val file = copyIn(uri, name)

            val publication = container.openPublication(file)
            if (publication == null) {
                file.delete()
                error(tr(R.string.unsupported_file, name))
            }
            try {
                addToLibrary(publication, name, filePath = file.absolutePath, sourceUri = null)
            } catch (e: Exception) {
                file.delete()
                throw e
            } finally {
                publication.close()
            }
        }
    }

    /** File found in a scanned folder: read in place, never copied, never deleted by the app. */
    suspend fun importInPlace(uri: Uri, name: String): Result<Book> = withContext(Dispatchers.IO) {
        runCatching {
            if (Converters.needsConversion(name)) {
                // Formats that need converting keep a converted copy; the original stays where it is.
                val file = copyIn(uri, name)
                val publication = container.openPublication(file)
                if (publication == null) { file.delete(); error(tr(R.string.unsupported_file, name)) }
                try {
                    return@runCatching addToLibrary(publication, name, filePath = file.absolutePath, sourceUri = uri.toString())
                } catch (e: Exception) {
                    file.delete(); throw e
                } finally {
                    publication.close()
                }
            }
            val publication = container.openPublication(uri) ?: error(tr(R.string.unsupported_file, name))
            try {
                addToLibrary(publication, name, filePath = "", sourceUri = uri.toString())
            } finally {
                publication.close()
            }
        }
    }

    /** Copies a file into the app's storage, converting it first if the reader can't open it as it is. */
    private fun copyIn(uri: Uri, name: String): File {
        val id = UUID.randomUUID().toString()
        val ext = Converters.extension(name).ifBlank { "bin" }
        val input = context.contentResolver.openInputStream(uri) ?: error(tr(R.string.couldnt_read, name))
        if (!Converters.needsConversion(name)) {
            val file = File(booksDir, "$id.$ext")
            input.use { inp -> file.outputStream().use { out -> inp.copyTo(out) } }
            return file
        }
        val temp = File(context.cacheDir, "$id.$ext")
        try {
            input.use { inp -> temp.outputStream().use { out -> inp.copyTo(out) } }
            return Converters.convert(temp, name, booksDir, id)
        } catch (e: DrmException) {
            error(tr(R.string.drm_locked, name))
        } catch (e: OutOfMemoryError) {
            error(tr(R.string.unsupported_file, name))
        } catch (e: Exception) {
            if (e is IllegalStateException && e.message?.contains(name) == true) throw e
            error(tr(R.string.unsupported_file, name))
        } finally {
            temp.delete()
        }
    }

    private suspend fun addToLibrary(publication: Publication, name: String, filePath: String, sourceUri: String?): Book {
        val format = when {
            publication.conformsTo(Publication.Profile.EPUB) -> "epub"
            publication.conformsTo(Publication.Profile.PDF) -> "pdf"
            publication.conformsTo(Publication.Profile.DIVINA) -> "cbz"
            else -> error(tr(R.string.format_not_supported, name))
        }
        val coverFile = publication.cover()?.let { bitmap ->
            File(coversDir, "${UUID.randomUUID()}.jpg").also { f ->
                f.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 88, it) }
            }
        }
        val book = Book(
            title = publication.metadata.title?.takeIf { it.isNotBlank() } ?: name.substringBeforeLast('.'),
            author = publication.metadata.authors.joinToString { it.name }.ifBlank { null },
            filePath = filePath,
            sourceUri = sourceUri,
            format = format,
            coverPath = coverFile?.absolutePath,
        )
        return book.copy(id = container.db.bookDao().insert(book))
    }

    /** Removes a book from the library. Only the app's own copies are deleted; files in your folders are left alone. */
    suspend fun delete(book: Book) = withContext(Dispatchers.IO) {
        removeRow(book)
        if (book.filePath.isNotEmpty()) File(book.filePath).delete()
        if (book.sourceUri != null) excluded.edit().putBoolean(book.sourceUri, true).apply()
        book.coverPath?.let { File(it).delete() }
    }

    /** Removes books without excluding them (used when a whole folder is removed). */
    suspend fun forget(book: Book) = withContext(Dispatchers.IO) {
        removeRow(book)
        if (book.filePath.isNotEmpty()) File(book.filePath).delete()
        book.coverPath?.let { File(it).delete() }
    }

    private suspend fun removeRow(book: Book) {
        // Character notes belong to the whole series: hand them to another volume before this one goes.
        book.seriesId?.let { sid ->
            container.db.seriesDao().volumes(sid).firstOrNull { it.id != book.id }?.let { container.db.characterDao().move(book.id, it.id) }
        }
        container.db.statsDao().reassign(book.id, book.removedId())
        container.db.bookDao().delete(book)
        container.db.seriesDao().deleteEmpty()
    }

    private fun displayName(uri: Uri): String? =
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
            ?: uri.lastPathSegment
}

/** How a book is recognized on another phone or in a backup. */
fun bookKey(title: String, author: String?, format: String) =
    "${title.trim().lowercase()}|${author.orEmpty().trim().lowercase()}|$format"

/** Stand-in id for the reading time of a book that isn't in the library: always negative, same on every phone. */
fun removedBookId(key: String): Long {
    var h = 1125899906842597L
    for (c in key) h = 31 * h + c.code
    return -((h and Long.MAX_VALUE).coerceAtLeast(1L))
}

fun Book.removedId() = removedBookId(bookKey(title, author, format))
